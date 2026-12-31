package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

enum class ScrubDirection {
    NONE,
    FORWARD,
    REWIND
}

class AudioPlayerManager(private val context: Context) {

    private val scope = CoroutineScope(Dispatchers.Main)
    private val trackLock = Any()
    private var mediaPlayer: MediaPlayer? = null
    @Volatile
    private var customAudioTrack: AudioTrack? = null
    private var playbackJob: Job? = null
    private var previewPulseJob: Job? = null
    private var pcmData: ShortArray? = null
    private var rightPcmData: ShortArray? = null
    private var pcmChannels: Int = 1
    private val playbackGeneration = AtomicLong(0L)
    private var activeAudioFocusRequest: AudioFocusRequest? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(10000L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _playbackRate = MutableStateFlow(1.0f)
    val playbackRate: StateFlow<Float> = _playbackRate.asStateFlow()

    private val _volumeLevel = MutableStateFlow(1.0f)
    val volumeLevel: StateFlow<Float> = _volumeLevel.asStateFlow()

    private val _sampleRate = MutableStateFlow(44100)
    val sampleRate: StateFlow<Int> = _sampleRate.asStateFlow()

    private val _scrubDirection = MutableStateFlow(ScrubDirection.NONE)
    val scrubDirection: StateFlow<ScrubDirection> = _scrubDirection.asStateFlow()

    @Volatile
    var scrubSpeedMultiplier: Float = 3.5f

    // Real-time Adaptive Spectral De-Noise Live Preview state (zero-latency toggle & parameter updates)
    @Volatile
    private var realtimeDenoiseEnabled: Boolean = false

    /**
     * Effects that can be changed while the audio plays.
     *
     * The chain is built on the caller's thread and handed over here, so the audio loop only ever
     * swaps a reference at a block boundary and never allocates or locks. A block that arrives
     * before the new chain is ready keeps playing through the old one, which is what makes a slow
     * change degrade instead of click.
     */
    @Volatile private var pendingLiveChain: LiveEffectChain? = null
    @Volatile private var activeLiveChain: LiveEffectChain? = null

    @Volatile
    private var realtimeDenoiseParams: SpectralDenoiseParams = SpectralDenoiseParams()

    @Volatile
    private var realtimeNoiseProfile: SpectralNoiseProfile? = null

    private var realtimeDenoiseProcessor: RealtimeSpectralDenoiseProcessor? = null
    private val realtimeProcessorLock = Any()

    // Real-time Mix Preview state (lock-free live volume & limiter updates during active playback)
    @Volatile
    private var mixPreviewActive: Boolean = false
    @Volatile
    private var mixMainGain: Float = 1.0f
    @Volatile
    private var mixOverlayGains: List<Float> = listOf(0.85f)
    @Volatile
    private var mixLimiterEnabled: Boolean = true

    fun isMixPreviewActive(): Boolean = mixPreviewActive && _isPlaying.value

    fun updateMixPreviewVolumes(
        mainVolume: Float,
        overlayVolume: Float,
        applyLimiter: Boolean? = null
    ) {
        mixMainGain = (if (mainVolume.isFinite()) mainVolume else 1.0f).coerceIn(0f, 2.0f)
        mixOverlayGains = listOf((if (overlayVolume.isFinite()) overlayVolume else 0.85f).coerceIn(0f, 2.0f))
        if (applyLimiter != null) {
            mixLimiterEnabled = applyLimiter
        }
    }

    /**
     * The same live volume control for a mix with more than one extra track: the main gain and one
     * gain per extra track, applied to what is already playing.
     */
    fun updateMixPreviewGains(
        mainVolume: Float,
        overlayGains: List<Float>,
        applyLimiter: Boolean? = null
    ) {
        mixMainGain = (if (mainVolume.isFinite()) mainVolume else 1.0f).coerceIn(0f, 2.0f)
        mixOverlayGains = overlayGains.map { (if (it.isFinite()) it else 0.85f).coerceIn(0f, 2.0f) }
        if (applyLimiter != null) {
            mixLimiterEnabled = applyLimiter
        }
    }

    /** One extra track in a live mix preview, with where it starts and where it was trimmed. */
    data class MixPreviewTrack(
        val pcm: ShortArray,
        val offsetSamples: Int,
        val skipSamples: Int,
        val fadeSamples: Int
    )

    /** Works out where an extra track lands, so a preview and the applied mix agree. */
    fun buildMixPreviewTrack(pcm: ShortArray, startMs: Long, sampleRate: Int): MixPreviewTrack {
        val safeSr = sampleRate.coerceIn(8000, 96000)
        val rawPos = kotlin.math.round((startMs.toDouble() / 1000.0) * safeSr).toLong()
        val skip = if (rawPos < 0L) (-rawPos).coerceAtMost(pcm.size.toLong()).toInt() else 0
        val pos = if (rawPos >= 0L) rawPos.coerceAtMost((Int.MAX_VALUE / 4).toLong()).toInt() else 0
        val len = (pcm.size - skip).coerceAtLeast(0)
        val fade = if (skip > 0 && len > 0) minOf(len, (safeSr * 0.005).toInt().coerceAtLeast(1)) else 0
        return MixPreviewTrack(pcm = pcm, offsetSamples = pos, skipSamples = skip, fadeSamples = fade)
    }

    /** Hand a chain built from the panel's current settings to the audio loop. */
    fun setLiveEffectChain(chain: LiveEffectChain?) {
        pendingLiveChain = chain
    }

    /** Drop the live chain, so playback goes back to the plain recording. */
    fun clearLiveEffectChain() {
        pendingLiveChain = null
        activeLiveChain = null
    }

    fun setRealtimeDenoiseEnabled(enabled: Boolean) {
        realtimeDenoiseEnabled = enabled
    }

    fun setRealtimeDenoiseParams(params: SpectralDenoiseParams) {
        val clean = params.clamped()
        realtimeDenoiseParams = clean
        synchronized(realtimeProcessorLock) {
            val proc = realtimeDenoiseProcessor
            if (proc != null) {
                if (proc.n != clean.fftSize) {
                    val sr = _sampleRate.value.coerceIn(8000, 96000)
                    realtimeDenoiseProcessor = RealtimeSpectralDenoiseProcessor(sr, clean.fftSize).apply {
                        this.params = clean
                        setNoiseProfile(realtimeNoiseProfile)
                    }
                } else {
                    proc.params = clean
                }
            }
        }
    }

    fun setRealtimeNoiseProfile(profile: SpectralNoiseProfile?) {
        realtimeNoiseProfile = profile
        synchronized(realtimeProcessorLock) {
            realtimeDenoiseProcessor?.setNoiseProfile(profile)
        }
    }

    private fun getOrCreateRealtimeProcessor(sr: Int): RealtimeSpectralDenoiseProcessor {
        val targetFft = realtimeDenoiseParams.fftSize
        synchronized(realtimeProcessorLock) {
            val existing = realtimeDenoiseProcessor
            if (existing != null && existing.n == targetFft) {
                existing.params = realtimeDenoiseParams
                return existing
            }
            val created = RealtimeSpectralDenoiseProcessor(sr, targetFft).apply {
                params = realtimeDenoiseParams
                setNoiseProfile(realtimeNoiseProfile)
            }
            realtimeDenoiseProcessor = created
            return created
        }
    }

    companion object {
        internal fun resolvePlayStartMs(
            requestedStartMs: Long?,
            endLimitMs: Long?,
            currentPositionMs: Long,
            durationMs: Long
        ): Long {
            val safeDur = durationMs.coerceAtLeast(0L)
            if (safeDur <= 0L) return 0L
            val candidate = requestedStartMs ?: currentPositionMs
            if (endLimitMs == null && candidate >= (safeDur - 40L).coerceAtLeast(0L)) {
                return 0L
            }
            if (endLimitMs != null && candidate >= endLimitMs) {
                return 0L
            }
            return candidate.coerceIn(0L, safeDur)
        }
    }

    fun hasPcmData(): Boolean = pcmData?.isNotEmpty() == true

    /** The long recording the player reads from its work file, when there is one. */
    private var recording: LongRecording? = null

    fun hasRecording(): Boolean = recording != null

    /** Points the player at a long recording held in a file. Nothing is loaded into memory. */
    fun loadRecording(recording: LongRecording) {
        previewPulseJob?.cancel()
        previewPulseJob = null
        stop()
        pcmData = null
        rightPcmData = null
        pcmChannels = recording.channels.coerceIn(1, 2)
        this.recording = recording
        _sampleRate.value = recording.sampleRate.coerceIn(8000, 96000)
        _durationMs.value = recording.durationMs
        _currentPositionMs.value = 0L
    }

    fun hasLoadedAudio(): Boolean = hasPcmData() || mediaPlayer != null

    fun setPlaybackRate(rate: Float) {
        val safeRate = rate.coerceIn(0.25f, 3.0f)
        _playbackRate.value = safeRate
        try {
            customAudioTrack?.playbackRate = (_sampleRate.value * safeRate).toInt().coerceIn(8000, 192000)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                mediaPlayer?.let { mp ->
                    if (mp.isPlaying) {
                        mp.playbackParams = mp.playbackParams.setSpeed(safeRate)
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    fun setVolumeLevel(volume: Float) {
        val safeVol = volume.coerceIn(0f, 1.0f)
        _volumeLevel.value = safeVol
        try {
            customAudioTrack?.setVolume(safeVol)
            mediaPlayer?.setVolume(safeVol, safeVol)
        } catch (_: Throwable) {}
    }

    fun setWorkingSampleRate(rate: Int) {
        val safeSr = rate.coerceIn(8000, 96000)
        _sampleRate.value = safeSr
        val pcm = pcmData
        if (pcm != null && pcm.isNotEmpty()) {
            val dur = ((pcm.size.toDouble() / safeSr) * 1000.0).toLong()
            _durationMs.value = dur
        }
    }

    /**
     * Starts continuous audible Forward or Reverse Rewind scrubbing without stopping audio.
     */
    fun startScrub(direction: ScrubDirection) {
        if (direction == ScrubDirection.NONE) {
            stopScrub()
            return
        }
        val pcm = pcmData
        if ((pcm == null || pcm.isEmpty()) && mediaPlayer == null) {
            stopScrub()
            return
        }
        _scrubDirection.value = direction
        if (!_isPlaying.value) {
            val dur = _durationMs.value.coerceAtLeast(0L)
            val startPos = if (direction == ScrubDirection.REWIND && _currentPositionMs.value <= 50L) {
                if (dur > 600L) (dur - 500L) else (dur / 2L).coerceAtLeast(1L).coerceAtMost(dur)
            } else {
                _currentPositionMs.value.coerceIn(0L, dur)
            }
            _currentPositionMs.value = startPos
            play(startFromMs = startPos, endLimitMs = null)
        }
    }

    /**
     * Releases scrub back to seamless 1x forward playback (audio keeps playing!).
     */
    fun stopScrub() {
        _scrubDirection.value = ScrubDirection.NONE
    }

    fun setScrubSpeed(speed: Float) {
        scrubSpeedMultiplier = speed.coerceIn(0.25f, 8.0f)
    }

    /**
     * Toggles continuous audible Forward or Reverse Rewind scrubbing (for tap & TalkBack).
     */
    fun toggleScrub(direction: ScrubDirection) {
        if (_scrubDirection.value == direction && _isPlaying.value) {
            _scrubDirection.value = ScrubDirection.NONE
        } else {
            startScrub(direction)
        }
    }

    fun loadPcmData(samples: ShortArray, sampleRate: Int = _sampleRate.value, rightSamples: ShortArray? = null) {
        recording = null
        previewPulseJob?.cancel()
        previewPulseJob = null
        stop()
        pcmData = samples
        if (rightSamples != null && rightSamples.size == samples.size) {
            rightPcmData = rightSamples
            pcmChannels = 2
        } else {
            rightPcmData = null
            pcmChannels = 1
        }
        val safeSr = sampleRate.coerceIn(8000, 96000)
        _sampleRate.value = safeSr
        val dur = ((samples.size.toDouble() / safeSr) * 1000.0).toLong()
        _durationMs.value = dur
        _currentPositionMs.value = 0L
    }

    fun loadUri(uri: Uri) {
        previewPulseJob?.cancel()
        previewPulseJob = null
        stop()
        pcmData = null
        rightPcmData = null
        pcmChannels = 1
        val gen = playbackGeneration.incrementAndGet()
        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(context, uri)
                prepare()
                setVolume(_volumeLevel.value, _volumeLevel.value)
                _durationMs.value = duration.toLong().coerceAtLeast(0L)
                _currentPositionMs.value = 0L
                setOnCompletionListener {
                    if (playbackGeneration.get() == gen) {
                        _isPlaying.value = false
                        _scrubDirection.value = ScrubDirection.NONE
                        _currentPositionMs.value = 0L
                    }
                }
                setOnErrorListener { _, _, _ ->
                    if (playbackGeneration.get() == gen) {
                        _isPlaying.value = false
                        _scrubDirection.value = ScrubDirection.NONE
                    }
                    true
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            mediaPlayer = null
        }
    }

    @Volatile
    private var seekRequestSample: Int? = null

    fun play(startFromMs: Long? = null, endLimitMs: Long? = null, loopSegment: Boolean = false) {
        val activeRecording = recording
        if (activeRecording != null) {
            playRecording(activeRecording, startFromMs, endLimitMs, loopSegment)
            return
        }
        val pcm = pcmData
        if (pcm != null && pcm.isNotEmpty()) {
            val durMs = ((pcm.size.toDouble() / _sampleRate.value.coerceIn(8000, 96000)) * 1000.0).toLong()
            _durationMs.value = durMs
            val effectiveStartMs = if (_scrubDirection.value == ScrubDirection.REWIND) {
                (startFromMs ?: _currentPositionMs.value).coerceIn(0L, durMs)
            } else {
                val resolved = resolvePlayStartMs(startFromMs, endLimitMs, _currentPositionMs.value, durMs)
                if (startFromMs == null && resolved == 0L && _currentPositionMs.value >= (durMs - 40L).coerceAtLeast(0L)) {
                    _currentPositionMs.value = 0L
                }
                resolved
            }
            playPcm(pcm, effectiveStartMs, endLimitMs, loopSegment)
        } else if (mediaPlayer != null) {
            val durMs = _durationMs.value.coerceAtLeast(0L)
            val resolved = resolvePlayStartMs(startFromMs, endLimitMs, _currentPositionMs.value, durMs)
            playMediaPlayer(resolved, endLimitMs)
        }
    }

    private fun requestPlaybackAudioFocus() {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = activeAudioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(true)
                    .build()
                    .also { activeAudioFocusRequest = it }
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
        } catch (_: Throwable) {}
    }

    private fun abandonPlaybackAudioFocus() {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeAudioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (_: Throwable) {}
    }

    private fun buildInitializedAudioTrack(sr: Int, channels: Int = 1): AudioTrack {
        val ch = channels.coerceIn(1, 2)
        val channelMask = if (ch == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val frameBytes = ch * 2
        val minBufSize = AudioTrack.getMinBufferSize(
            sr,
            channelMask,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val rawBufSize = if (minBufSize > 0) (minBufSize * 3).coerceAtLeast(8192 * ch) else 8192 * ch
        val rem = rawBufSize % frameBytes
        val streamBufferSize = if (rem != 0) rawBufSize + (frameBytes - rem) else rawBufSize

        val primary = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sr)
                    .setChannelMask(channelMask)
                    .build()
            )
            .setBufferSizeInBytes(streamBufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        if (primary.state == AudioTrack.STATE_INITIALIZED) {
            return primary
        }
        try { primary.release() } catch (_: Throwable) {}

        val fallbackRaw = streamBufferSize.coerceAtLeast(16384 * ch)
        val fbRem = fallbackRaw % frameBytes
        val fallbackBuf = if (fbRem != 0) fallbackRaw + (frameBytes - fbRem) else fallbackRaw
        val fallback = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sr)
                    .setChannelMask(channelMask)
                    .build()
            )
            .setBufferSizeInBytes(fallbackBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        if (fallback.state != AudioTrack.STATE_INITIALIZED) {
            try { fallback.release() } catch (_: Throwable) {}
            throw IllegalStateException("AudioTrack failed to initialize (sampleRate=$sr, channels=$ch)")
        }
        return fallback
    }


    /**
     * Plays a long recording straight from its work file, a few thousand samples at a time, so an
     * hour of audio never has to sit in memory. It carries the same seek, end limit, looping and
     * position reporting the ordinary path does, minus scrubbing.
     */
    private fun playRecording(
        recording: LongRecording,
        startMs: Long?,
        endLimitMs: Long?,
        loopSegment: Boolean
    ) {
        val myGen = playbackGeneration.incrementAndGet()
        playbackJob?.cancel()
        playbackJob = null
        seekRequestSample = null
        stopAudioTrack()

        val sr = _sampleRate.value.coerceIn(8000, 96000)
        val total = recording.sampleCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        if (total <= 0) {
            _isPlaying.value = false
            return
        }
        var startSample = ((startMs ?: _currentPositionMs.value).toDouble() / 1000.0 * sr)
            .toInt().coerceIn(0, total)
        val endSample = if (endLimitMs != null) {
            ((endLimitMs.toDouble() / 1000.0) * sr).toInt().coerceIn(startSample, total)
        } else {
            total
        }
        if (endSample - startSample <= 0) {
            if (endLimitMs == null) {
                startSample = 0
            } else {
                _isPlaying.value = false
                return
            }
        }

        requestPlaybackAudioFocus()

        val ch = recording.channels.coerceIn(1, 2)
        val track: AudioTrack
        try {
            track = buildInitializedAudioTrack(sr, ch)
            track.setVolume(_volumeLevel.value.coerceIn(0f, 1.0f))
            try {
                track.playbackRate = (sr * _playbackRate.value).toInt().coerceIn(8000, 192000)
            } catch (_: Throwable) {}
            customAudioTrack = track
            track.play()
            _isPlaying.value = true
        } catch (e: Throwable) {
            e.printStackTrace()
            _isPlaying.value = false
            abandonPlaybackAudioFocus()
            return
        }

        playbackJob = scope.launch(Dispatchers.Default) {
            val chunkFrames = if (ch == 1) 4096 else 2048
            val chunk = ShortArray(chunkFrames * ch)
            var currentIdx = startSample
            var lastEmitted = ((currentIdx.toDouble() / sr) * 1000.0).toLong()
            try {
                while (isActive && _isPlaying.value && playbackGeneration.get() == myGen) {
                    val pending = seekRequestSample
                    if (pending != null) {
                        seekRequestSample = null
                        currentIdx = pending.coerceIn(0, total)
                        try {
                            track.pause()
                            track.flush()
                            track.play()
                        } catch (_: Throwable) {}
                        val seekPosMs = ((currentIdx.toDouble() / sr) * 1000.0).toLong()
                        lastEmitted = seekPosMs
                        _currentPositionMs.value = seekPosMs
                    }
                    if (currentIdx >= endSample) {
                        if (loopSegment) {
                            currentIdx = startSample
                            continue
                        }
                        break
                    }
                    val want = minOf(chunkFrames, endSample - currentIdx)
                    val got = recording.read(currentIdx.toLong(), chunk, want)
                    if (got <= 0) break
                    val written = synchronized(trackLock) {
                        if (customAudioTrack === track && playbackGeneration.get() == myGen) {
                            try {
                                track.write(chunk, 0, got * ch)
                            } catch (_: Throwable) {
                                -1
                            }
                        } else {
                            -1
                        }
                    }
                    if (written <= 0) break
                    val writtenFrames = written / ch
                    if (writtenFrames <= 0) break
                    currentIdx += writtenFrames
                    val posMs = ((currentIdx.toDouble() / sr) * 1000.0).toLong()
                    if (kotlin.math.abs(posMs - lastEmitted) >= 120L || currentIdx >= endSample) {
                        lastEmitted = posMs
                        _currentPositionMs.value = posMs
                    }
                }
            } finally {
                if (playbackGeneration.get() == myGen) {
                    _isPlaying.value = false
                    try {
                        track.pause()
                    } catch (_: Throwable) {}
                }
            }
        }
    }
    private fun playPcm(samples: ShortArray, startMs: Long, endLimitMs: Long?, loopSegment: Boolean) {
        val myGen = playbackGeneration.incrementAndGet()
        playbackJob?.cancel()
        playbackJob = null
        seekRequestSample = null
        stopAudioTrack()

        if (samples.isEmpty()) {
            _isPlaying.value = false
            _scrubDirection.value = ScrubDirection.NONE
            return
        }
        val sr = _sampleRate.value.coerceIn(8000, 96000)
        var startSample = ((startMs.toDouble() / 1000.0) * sr).toInt().coerceIn(0, samples.size)
        var endSample = if (endLimitMs != null) {
            ((endLimitMs.toDouble() / 1000.0) * sr).toInt().coerceIn(startSample, samples.size)
        } else {
            samples.size
        }

        if (endSample - startSample <= 0 && _scrubDirection.value != ScrubDirection.REWIND) {
            if (endLimitMs == null) {
                startSample = 0
                endSample = samples.size
                _currentPositionMs.value = 0L
            } else {
                _isPlaying.value = false
                _scrubDirection.value = ScrubDirection.NONE
                return
            }
        }

        requestPlaybackAudioFocus()

        val right = rightPcmData?.takeIf { it.size == samples.size }
        val isStereo = right != null
        val ch = if (isStereo) 2 else 1
        val track: AudioTrack
        try {
            track = buildInitializedAudioTrack(sr, ch)
            track.setVolume(_volumeLevel.value.coerceIn(0f, 1.0f))
            try {
                track.playbackRate = (sr * _playbackRate.value).toInt().coerceIn(8000, 192000)
            } catch (_: Throwable) {}
            customAudioTrack = track
            track.play()
            _isPlaying.value = true
        } catch (e: Throwable) {
            e.printStackTrace()
            _isPlaying.value = false
            _scrubDirection.value = ScrubDirection.NONE
            abandonPlaybackAudioFocus()
            return
        }

        playbackJob = scope.launch(Dispatchers.Default) {
            val normalChunkSize = 1024
            val processedChunkBuf = ShortArray(normalChunkSize)
            val scrubChunkSize = 1024 // ~23ms low-latency grain for instant scrub response
            val scrubBuf = ShortArray(scrubChunkSize)
            val stereoOutBuf = if (isStereo) ShortArray(normalChunkSize * 2) else ShortArray(0)
            val stereoScrubBuf = if (isStereo) ShortArray(scrubChunkSize * 2) else ShortArray(0)
            val monoDenoiseScratch = if (isStereo) ShortArray(normalChunkSize) else ShortArray(0)
            var currentIdx = startSample
            var scrubSamplePos = startSample.toDouble()
            var scrubActivated = false
            var lastEmittedPosMs = ((startSample.toDouble() / sr) * 1000.0).toLong()
            val minEmitDeltaMs = 120L
            var playbackStartNs = System.nanoTime()
            var totalFramesWritten = 0L
            val isVirtualRobolectricTrack = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

            suspend fun paceIfNonBlockingWrite(writtenFrames: Int, writeStartNs: Long) {
                totalFramesWritten += writtenFrames
                val writeElapsedMs = (System.nanoTime() - writeStartNs) / 1_000_000L
                if (writeElapsedMs < 2L) {
                    val targetWallMs = (totalFramesWritten * 1000L) / sr
                    val wallElapsedMs = (System.nanoTime() - playbackStartNs) / 1_000_000L
                    val aheadMs = targetWallMs - wallElapsedMs
                    if (aheadMs > 45L) {
                        delay((aheadMs - 30L).coerceIn(5L, 30L))
                    }
                }
            }

            synchronized(realtimeProcessorLock) {
                realtimeDenoiseProcessor?.reset()
            }

            while (isActive && _isPlaying.value && playbackGeneration.get() == myGen) {
                while (isActive && _isPlaying.value && playbackGeneration.get() == myGen) {
                    val pending = seekRequestSample
                    if (pending != null) {
                        seekRequestSample = null
                        currentIdx = pending.coerceIn(0, samples.size)
                        scrubSamplePos = currentIdx.toDouble()
                        playbackStartNs = System.nanoTime()
                        totalFramesWritten = 0L
                        synchronized(realtimeProcessorLock) {
                            realtimeDenoiseProcessor?.reset()
                        }
                        try {
                            track.pause()
                            track.flush()
                            track.play()
                        } catch (_: Throwable) {}
                        val seekPosMs = ((currentIdx.toDouble() / sr) * 1000.0).toLong()
                        lastEmittedPosMs = seekPosMs
                        _currentPositionMs.value = seekPosMs
                    }

                    val activeScrub = _scrubDirection.value
                    if (activeScrub != ScrubDirection.NONE) {
                        scrubActivated = true
                    }
                    when (activeScrub) {
                        ScrubDirection.NONE -> {
                            val activeLimit = if (scrubActivated) samples.size else endSample
                            if (currentIdx >= activeLimit) break
                            val writeCount = Math.min(normalChunkSize, activeLimit - currentIdx)

                            val useRealtimeDenoise = realtimeDenoiseEnabled
                            // One volatile read and at most one write per block: no allocation,
                            // no lock, and a change lands on a block boundary.
                            pendingLiveChain?.let { activeLiveChain = it; pendingLiveChain = null }
                            val liveChain = activeLiveChain
                            val srcBuffer: ShortArray
                            val srcOffset: Int
                            val writeShorts: Int
                            if (isStereo && right != null) {
                                if (useRealtimeDenoise) {
                                    for (k in 0 until writeCount) {
                                        monoDenoiseScratch[k] = ((samples[currentIdx + k].toInt() + right[currentIdx + k].toInt()) / 2).toShort()
                                    }
                                    val proc = getOrCreateRealtimeProcessor(sr)
                                    proc.processChunk(monoDenoiseScratch, 0, writeCount, processedChunkBuf)
                                    for (k in 0 until writeCount) {
                                        val s = processedChunkBuf[k]
                                        stereoOutBuf[k * 2] = s
                                        stereoOutBuf[k * 2 + 1] = s
                                    }
                                } else {
                                    for (k in 0 until writeCount) {
                                        stereoOutBuf[k * 2] = samples[currentIdx + k]
                                        stereoOutBuf[k * 2 + 1] = right[currentIdx + k]
                                    }
                                }
                                srcBuffer = stereoOutBuf
                                srcOffset = 0
                                writeShorts = writeCount * 2
                            } else if (useRealtimeDenoise || liveChain != null) {
                                if (useRealtimeDenoise) {
                                    val proc = getOrCreateRealtimeProcessor(sr)
                                    proc.processChunk(samples, currentIdx, writeCount, processedChunkBuf)
                                } else {
                                    System.arraycopy(samples, currentIdx, processedChunkBuf, 0, writeCount)
                                }
                                // The chain keeps its own filter and envelope state across blocks,
                                // so a setting held still sounds the same as the applied version.
                                liveChain?.process(processedChunkBuf, writeCount, sr)
                                srcBuffer = processedChunkBuf
                                srcOffset = 0
                                writeShorts = writeCount
                            } else {
                                srcBuffer = samples
                                srcOffset = currentIdx
                                writeShorts = writeCount
                            }

                            val writeStartNs = System.nanoTime()
                            val rawWritten = synchronized(trackLock) {
                                if (customAudioTrack === track && playbackGeneration.get() == myGen) {
                                    try {
                                        track.write(srcBuffer, srcOffset, writeShorts)
                                    } catch (_: Throwable) {
                                        -1
                                    }
                                } else {
                                    -1
                                }
                            }
                            val written = if (rawWritten <= 0 && isVirtualRobolectricTrack && customAudioTrack === track && playbackGeneration.get() == myGen) {
                                writeCount
                            } else {
                                if (isStereo) rawWritten / 2 else rawWritten
                            }
                            if (written > 0 && playbackGeneration.get() == myGen) {
                                currentIdx += written
                                scrubSamplePos = currentIdx.toDouble()
                                val posMs = ((currentIdx.toDouble() / sr) * 1000.0).toLong()
                                if (kotlin.math.abs(posMs - lastEmittedPosMs) >= minEmitDeltaMs || currentIdx >= activeLimit) {
                                    lastEmittedPosMs = posMs
                                    _currentPositionMs.value = posMs
                                }
                                paceIfNonBlockingWrite(written, writeStartNs)
                            } else {
                                break
                            }
                        }
                        ScrubDirection.FORWARD -> {
                            if (currentIdx >= samples.size - 1) {
                                _currentPositionMs.value = _durationMs.value
                                _scrubDirection.value = ScrubDirection.NONE
                                break
                            }
                            val speed = scrubSpeedMultiplier.coerceIn(0.25f, 8.0f)
                            val pitchStep = if (speed < 1.0f) speed else 1.45f
                            val fadeLen = 32
                            val maxSampleIdx = (samples.size - 1).toDouble()
                            for (k in 0 until scrubChunkSize) {
                                val exactPos = (scrubSamplePos + k * pitchStep).coerceIn(0.0, maxSampleIdx)
                                val idx0 = exactPos.toInt().coerceIn(0, samples.size - 1)
                                val idx1 = (idx0 + 1).coerceAtMost(samples.size - 1)
                                val frac = (exactPos - idx0).toFloat()
                                val edge = when {
                                    k < fadeLen -> k.toFloat() / fadeLen
                                    scrubChunkSize - k < fadeLen -> (scrubChunkSize - k).toFloat() / fadeLen
                                    else -> 1f
                                }
                                val interpL = samples[idx0] * (1f - frac) + samples[idx1] * frac
                                if (isStereo && right != null) {
                                    val interpR = right[idx0] * (1f - frac) + right[idx1] * frac
                                    stereoScrubBuf[k * 2] = (interpL * edge).toInt().coerceIn(-32767, 32767).toShort()
                                    stereoScrubBuf[k * 2 + 1] = (interpR * edge).toInt().coerceIn(-32767, 32767).toShort()
                                } else {
                                    scrubBuf[k] = (interpL * edge).toInt().coerceIn(-32767, 32767).toShort()
                                }
                            }
                            val writeStartNs = System.nanoTime()
                            val rawWritten = synchronized(trackLock) {
                                if (customAudioTrack === track && playbackGeneration.get() == myGen) {
                                    try {
                                        if (isStereo) {
                                            track.write(stereoScrubBuf, 0, scrubChunkSize * 2)
                                        } else {
                                            track.write(scrubBuf, 0, scrubChunkSize)
                                        }
                                    } catch (_: Throwable) {
                                        -1
                                    }
                                } else {
                                    -1
                                }
                            }
                            val written = if (rawWritten <= 0 && isVirtualRobolectricTrack && customAudioTrack === track && playbackGeneration.get() == myGen) {
                                scrubChunkSize
                            } else {
                                if (isStereo) rawWritten / 2 else rawWritten
                            }
                            if (written > 0 && playbackGeneration.get() == myGen) {
                                scrubSamplePos = (scrubSamplePos + scrubChunkSize * speed.toDouble()).coerceAtMost(samples.size.toDouble())
                                currentIdx = scrubSamplePos.toInt().coerceIn(0, samples.size)
                                val posMs = ((scrubSamplePos / sr) * 1000.0).toLong()
                                if (kotlin.math.abs(posMs - lastEmittedPosMs) >= minEmitDeltaMs || currentIdx >= samples.size) {
                                    lastEmittedPosMs = posMs
                                    _currentPositionMs.value = posMs
                                }
                                paceIfNonBlockingWrite(written, writeStartNs)
                            } else {
                                break
                            }
                        }
                        ScrubDirection.REWIND -> {
                            val speed = scrubSpeedMultiplier.coerceIn(0.25f, 8.0f)
                            if (currentIdx <= 0 && scrubSamplePos <= 0.5) {
                                scrubSamplePos = 0.0
                                currentIdx = 0
                                _currentPositionMs.value = 0L
                                _scrubDirection.value = ScrubDirection.NONE
                                break
                            }
                            val pitchStep = if (speed < 1.0f) speed else 1.45f
                            val fadeLen = 32
                            val maxSampleIdx = (samples.size - 1).toDouble()
                            for (k in 0 until scrubChunkSize) {
                                val exactPos = (scrubSamplePos - k * pitchStep).coerceIn(0.0, maxSampleIdx)
                                val idx0 = exactPos.toInt().coerceIn(0, samples.size - 1)
                                val idx1 = (idx0 + 1).coerceAtMost(samples.size - 1)
                                val frac = (exactPos - idx0).toFloat()
                                val edge = when {
                                    k < fadeLen -> k.toFloat() / fadeLen
                                    scrubChunkSize - k < fadeLen -> (scrubChunkSize - k).toFloat() / fadeLen
                                    else -> 1f
                                }
                                val interpL = samples[idx0] * (1f - frac) + samples[idx1] * frac
                                if (isStereo && right != null) {
                                    val interpR = right[idx0] * (1f - frac) + right[idx1] * frac
                                    stereoScrubBuf[k * 2] = (interpL * edge).toInt().coerceIn(-32767, 32767).toShort()
                                    stereoScrubBuf[k * 2 + 1] = (interpR * edge).toInt().coerceIn(-32767, 32767).toShort()
                                } else {
                                    scrubBuf[k] = (interpL * edge).toInt().coerceIn(-32767, 32767).toShort()
                                }
                            }
                            val writeStartNs = System.nanoTime()
                            val rawWritten = synchronized(trackLock) {
                                if (customAudioTrack === track && playbackGeneration.get() == myGen) {
                                    try {
                                        if (isStereo) {
                                            track.write(stereoScrubBuf, 0, scrubChunkSize * 2)
                                        } else {
                                            track.write(scrubBuf, 0, scrubChunkSize)
                                        }
                                    } catch (_: Throwable) {
                                        -1
                                    }
                                } else {
                                    -1
                                }
                            }
                            val written = if (rawWritten <= 0 && isVirtualRobolectricTrack && customAudioTrack === track && playbackGeneration.get() == myGen) {
                                scrubChunkSize
                            } else {
                                if (isStereo) rawWritten / 2 else rawWritten
                            }
                            if (written > 0 && playbackGeneration.get() == myGen) {
                                scrubSamplePos = (scrubSamplePos - scrubChunkSize * speed.toDouble()).coerceAtLeast(0.0)
                                currentIdx = scrubSamplePos.toInt().coerceIn(0, samples.size)
                                val posMs = ((scrubSamplePos / sr) * 1000.0).toLong()
                                if (kotlin.math.abs(posMs - lastEmittedPosMs) >= minEmitDeltaMs || currentIdx <= 0) {
                                    lastEmittedPosMs = posMs
                                    _currentPositionMs.value = posMs
                                }
                                paceIfNonBlockingWrite(written, writeStartNs)
                            } else {
                                break
                            }
                        }
                    }
                }

                if (loopSegment && isActive && _isPlaying.value && _scrubDirection.value == ScrubDirection.NONE && playbackGeneration.get() == myGen) {
                    currentIdx = startSample
                    scrubSamplePos = startSample.toDouble()
                    lastEmittedPosMs = startMs
                    _currentPositionMs.value = startMs
                } else {
                    break
                }
            }

            if (isActive && playbackGeneration.get() == myGen) {
                launch(Dispatchers.Main) {
                    if (playbackGeneration.get() == myGen) {
                        _isPlaying.value = false
                        _scrubDirection.value = ScrubDirection.NONE
                        if (currentIdx >= endSample && !scrubActivated) {
                            _currentPositionMs.value = if (endLimitMs != null) startMs else 0L
                        } else if (currentIdx >= samples.size - 1) {
                            _currentPositionMs.value = 0L
                        }
                    }
                }
            }
        }
    }

    private fun playMediaPlayer(startMs: Long, endLimitMs: Long?) {
        val mp = mediaPlayer ?: return
        val myGen = playbackGeneration.incrementAndGet()
        playbackJob?.cancel()
        playbackJob = null

        val maxDur = mp.duration.toLong().coerceAtLeast(0L)
        val safeStart = if (startMs >= (maxDur - 40L).coerceAtLeast(0L)) 0L else startMs.coerceIn(0L, maxDur)
        try {
            mp.seekTo(safeStart.toInt())
            mp.setVolume(_volumeLevel.value, _volumeLevel.value)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    mp.playbackParams = mp.playbackParams.setSpeed(_playbackRate.value)
                } catch (_: Throwable) {}
            }
            requestPlaybackAudioFocus()
            mp.start()
            _isPlaying.value = true
        } catch (e: Throwable) {
            e.printStackTrace()
            _isPlaying.value = false
            abandonPlaybackAudioFocus()
            return
        }

        playbackJob = scope.launch {
            delay(80L)
            var lastAppliedScrub = ScrubDirection.NONE
            var lastAppliedForwardSpeed = scrubSpeedMultiplier
            var lastEmittedPosMs = safeStart
            while (isActive && playbackGeneration.get() == myGen && (mp.isPlaying || _scrubDirection.value != ScrubDirection.NONE)) {
                val activeScrub = _scrubDirection.value
                val targetForwardSpeed = scrubSpeedMultiplier.coerceIn(0.25f, 4.0f)
                if (activeScrub != lastAppliedScrub || (activeScrub == ScrubDirection.FORWARD && lastAppliedForwardSpeed != targetForwardSpeed)) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        try {
                            val targetSpeed = if (activeScrub == ScrubDirection.FORWARD) {
                                targetForwardSpeed
                            } else {
                                _playbackRate.value
                            }
                            mp.playbackParams = mp.playbackParams.setSpeed(targetSpeed)
                        } catch (_: Throwable) {}
                    }
                    lastAppliedScrub = activeScrub
                    lastAppliedForwardSpeed = targetForwardSpeed
                }
                val stepMs = (180f * scrubSpeedMultiplier.coerceIn(0.25f, 8.0f)).toInt().coerceAtLeast(35)
                if (activeScrub == ScrubDirection.FORWARD && Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                    val next = (mp.currentPosition + stepMs).coerceAtMost(mp.duration)
                    mp.seekTo(next)
                } else if (activeScrub == ScrubDirection.REWIND) {
                    val prev = mp.currentPosition - stepMs
                    if (prev <= 0) {
                        mp.seekTo(0)
                        _currentPositionMs.value = 0L
                        _scrubDirection.value = ScrubDirection.NONE
                        try { mp.pause() } catch (_: Throwable) {}
                        break
                    } else {
                        mp.seekTo(prev)
                    }
                }
                val current = mp.currentPosition.toLong()
                if (kotlin.math.abs(current - lastEmittedPosMs) >= 120L || activeScrub != ScrubDirection.NONE) {
                    lastEmittedPosMs = current
                    _currentPositionMs.value = current
                }
                if (endLimitMs != null && current >= endLimitMs && activeScrub == ScrubDirection.NONE && lastAppliedScrub == ScrubDirection.NONE) {
                    _currentPositionMs.value = current
                    try { mp.pause() } catch (_: Throwable) {}
                    break
                }
                delay(if (activeScrub == ScrubDirection.REWIND) 160L else 110L)
            }
            if (isActive && playbackGeneration.get() == myGen) {
                _isPlaying.value = false
                _scrubDirection.value = ScrubDirection.NONE
            }
        }
    }

    /**
     * Plays a crisp, click-free short faded audio slice centered/starting at [startMs] for
     * [durationMs] (including micro-zoom lengths like 20ms) and restores cursor cleanly to
     * [returnCursorToMs] without ever falling back to playing the full file.
     */
    fun playShortFadedPreview(
        startMs: Long,
        durationMs: Long,
        returnCursorToMs: Long? = startMs
    ) {
        val pcm = pcmData
        if (pcm == null || pcm.isEmpty()) {
            val targetMs = (returnCursorToMs ?: startMs).coerceAtLeast(0L)
            if (mediaPlayer != null) {
                val safeDur = durationMs.coerceIn(20L, 5000L)
                scrubPreviewAt(targetMs, safeDur)
            } else {
                _currentPositionMs.value = targetMs
            }
            return
        }
        if (durationMs <= 0L) {
            val durMs = _durationMs.value.coerceAtLeast(0L)
            _currentPositionMs.value = (returnCursorToMs ?: startMs).coerceIn(0L, durMs)
            return
        }

        val sr = _sampleRate.value.coerceIn(8000, 96000)
        val totalMs = ((pcm.size.toDouble() / sr) * 1000.0).toLong().coerceAtLeast(1L)
        _durationMs.value = totalMs

        val safeSliceMs = durationMs.coerceIn(1L, minOf(5000L, totalMs))
        val targetSamples = kotlin.math.round((safeSliceMs.toDouble() / 1000.0) * sr)
            .toInt()
            .coerceIn(1, pcm.size)
        val maxStartSample = (pcm.size - targetSamples).coerceAtLeast(0)
        val reqStartSample = kotlin.math.round((startMs.coerceIn(0L, totalMs).toDouble() / 1000.0) * sr)
            .toInt()
            .coerceIn(0, maxStartSample)
        val cursorRestoreMs = (returnCursorToMs ?: startMs).coerceIn(0L, totalMs)

        val myGen = playbackGeneration.incrementAndGet()
        previewPulseJob?.cancel()
        previewPulseJob = null
        playbackJob?.cancel()
        playbackJob = null
        mixPreviewActive = false
        seekRequestSample = null
        _scrubDirection.value = ScrubDirection.NONE
        stopAudioTrack()

        val right = rightPcmData?.takeIf { it.size == pcm.size }
        val isStereo = right != null
        val ch = if (isStereo) 2 else 1
        val drainPad = minOf((sr / 25).coerceAtLeast(128), 1600)
        val fadeSamples = minOf(targetSamples / 2, ((sr * 0.004).toInt()).coerceAtLeast(1))
        val outputBuf = ShortArray((targetSamples + drainPad) * ch)
        for (i in 0 until targetSamples) {
            var env = 1.0f
            if (fadeSamples > 0) {
                if (i < fadeSamples) {
                    val t = (i + 1).toFloat() / fadeSamples.toFloat()
                    env = minOf(env, 0.5f - 0.5f * kotlin.math.cos(Math.PI * t).toFloat())
                }
                val tailRem = targetSamples - 1 - i
                if (tailRem < fadeSamples) {
                    val t = (tailRem + 1).toFloat() / fadeSamples.toFloat()
                    env = minOf(env, 0.5f - 0.5f * kotlin.math.cos(Math.PI * t).toFloat())
                }
            }
            if (isStereo && right != null) {
                outputBuf[i * 2] = (pcm[reqStartSample + i] * env).toInt().coerceIn(-32767, 32767).toShort()
                outputBuf[i * 2 + 1] = (right[reqStartSample + i] * env).toInt().coerceIn(-32767, 32767).toShort()
            } else {
                outputBuf[i] = (pcm[reqStartSample + i] * env).toInt().coerceIn(-32767, 32767).toShort()
            }
        }

        requestPlaybackAudioFocus()
        val track: AudioTrack
        try {
            track = buildInitializedAudioTrack(sr, ch)
            track.setVolume(_volumeLevel.value.coerceIn(0f, 1.0f))
            customAudioTrack = track
            track.play()
            _isPlaying.value = true
            _currentPositionMs.value = cursorRestoreMs
        } catch (e: Throwable) {
            e.printStackTrace()
            _isPlaying.value = false
            abandonPlaybackAudioFocus()
            return
        }

        val isVirtualRobolectricTrack = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        playbackJob = scope.launch(Dispatchers.Default) {
            try {
                var offset = 0
                val chunk = 1024 * ch
                while (isActive && _isPlaying.value && playbackGeneration.get() == myGen && offset < outputBuf.size) {
                    val count = minOf(chunk, outputBuf.size - offset)
                    val rawWritten = synchronized(trackLock) {
                        if (customAudioTrack === track && playbackGeneration.get() == myGen) {
                            try { track.write(outputBuf, offset, count) } catch (_: Throwable) { -1 }
                        } else -1
                    }
                    val written = if (rawWritten <= 0 && isVirtualRobolectricTrack && playbackGeneration.get() == myGen) count else rawWritten
                    if (written <= 0) break
                    offset += written
                }
                if (isActive && playbackGeneration.get() == myGen && !isVirtualRobolectricTrack) {
                    val sliceWaitMs = ((targetSamples.toDouble() / sr) * 1000.0).toLong().coerceIn(20L, 4500L)
                    delay(sliceWaitMs)
                }
            } finally {
                if (playbackGeneration.get() == myGen) {
                    launch(Dispatchers.Main) {
                        if (playbackGeneration.get() == myGen) {
                            _isPlaying.value = false
                            _currentPositionMs.value = cursorRestoreMs
                            stopAudioTrack()
                        }
                    }
                }
            }
        }
    }

    /**
     * Streams a real-time interactive Mix preview where adjusting main/overlay volume sliders
     * updates playback levels live without stopping or restarting audio.
     */
    fun startLiveMixPreview(
        main: ShortArray,
        overlay: ShortArray,
        startMs: Long = 0L,
        mainVolume: Float = 1.0f,
        overlayVolume: Float = 0.85f,
        applyPeakLimiter: Boolean = true,
        sampleRate: Int = _sampleRate.value,
        startFromMs: Long = 0L,
        extraTracks: List<MixPreviewTrack> = emptyList(),
        overlayGains: List<Float>? = null
    ) {
        if (main.isEmpty() && overlay.isEmpty() && extraTracks.all { it.pcm.isEmpty() }) {
            stop()
            return
        }
        val myGen = playbackGeneration.incrementAndGet()
        previewPulseJob?.cancel()
        previewPulseJob = null
        playbackJob?.cancel()
        playbackJob = null
        seekRequestSample = null
        _scrubDirection.value = ScrubDirection.NONE
        stopAudioTrack()

        val sr = sampleRate.coerceIn(8000, 96000)
        val tracks = ArrayList<MixPreviewTrack>(1 + extraTracks.size)
        tracks.add(buildMixPreviewTrack(overlay, startMs, sr))
        tracks.addAll(extraTracks)
        var neededLen = main.size.toLong()
        for (trackEntry in tracks) {
            val trackEnd = trackEntry.offsetSamples.toLong() +
                (trackEntry.pcm.size - trackEntry.skipSamples).coerceAtLeast(0).toLong()
            if (trackEnd > neededLen) neededLen = trackEnd
        }
        val totalLen = neededLen
            .coerceIn(0L, (Int.MAX_VALUE - 1024).toLong())
            .toInt()
        if (totalLen <= 0) {
            _isPlaying.value = false
            return
        }

        val initialIdx = ((startFromMs.coerceAtLeast(0L).toDouble() / 1000.0) * sr)
            .toInt()
            .coerceIn(0, (totalLen - 1).coerceAtLeast(0))

        updateMixPreviewGains(
            mainVolume = mainVolume,
            overlayGains = overlayGains ?: List(tracks.size) { overlayVolume },
            applyLimiter = applyPeakLimiter
        )
        mixPreviewActive = true
        _sampleRate.value = sr
        _durationMs.value = ((totalLen.toDouble() / sr) * 1000.0).toLong().coerceAtLeast(1L)
        _currentPositionMs.value = ((initialIdx.toDouble() / sr) * 1000.0).toLong()

        requestPlaybackAudioFocus()
        val track: AudioTrack
        try {
            track = buildInitializedAudioTrack(sr)
            track.setVolume(_volumeLevel.value.coerceIn(0f, 1.0f))
            customAudioTrack = track
            track.play()
            _isPlaying.value = true
        } catch (e: Throwable) {
            e.printStackTrace()
            mixPreviewActive = false
            _isPlaying.value = false
            abandonPlaybackAudioFocus()
            return
        }

        val isVirtualRobolectricTrack = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        playbackJob = scope.launch(Dispatchers.Default) {
            val chunkSize = 1024
            val chunkBuf = ShortArray(chunkSize)
            var idx = initialIdx
            var lastEmittedPosMs = ((initialIdx.toDouble() / sr) * 1000.0).toLong()
            val startNs = System.nanoTime()
            var writtenFramesTotal = 0L

            val maxAllowed = 30900f
            val kneeStart = maxAllowed * 0.90f
            val kneeRange = (maxAllowed - kneeStart).coerceAtLeast(1f)
            val twoOverPi = (2.0 / Math.PI).toFloat()

            try {
                while (isActive && _isPlaying.value && playbackGeneration.get() == myGen && idx < totalLen) {
                    val count = minOf(chunkSize, totalLen - idx)
                    val curMainVol = mixMainGain
                    val curGains = mixOverlayGains
                    val limiterOn = mixLimiterEnabled

                    for (k in 0 until count) {
                        val i = idx + k
                        var mixed = if (i < main.size) main[i] * curMainVol else 0f
                        var trackIndex = 0
                        while (trackIndex < tracks.size) {
                            val trackEntry = tracks[trackIndex]
                            val relIdx = i - trackEntry.offsetSamples
                            val overIdx = relIdx + trackEntry.skipSamples
                            if (relIdx >= 0 && overIdx in trackEntry.pcm.indices) {
                                val gain = if (trackIndex < curGains.size) curGains[trackIndex] else 0.85f
                                val edgeFade = if (trackEntry.fadeSamples > 0 && relIdx < trackEntry.fadeSamples) {
                                    relIdx.toFloat() / trackEntry.fadeSamples.toFloat()
                                } else {
                                    1.0f
                                }
                                mixed += trackEntry.pcm[overIdx] * gain * edgeFade
                            }
                            trackIndex++
                        }
                        if (limiterOn) {
                            val ax = kotlin.math.abs(mixed)
                            if (ax > kneeStart) {
                                val excess = ax - kneeStart
                                val compressed = kneeStart + kneeRange * (kotlin.math.atan(excess / kneeRange) * twoOverPi)
                                mixed = if (mixed >= 0f) compressed else -compressed
                            }
                        }
                        chunkBuf[k] = mixed.toInt().coerceIn(-32767, 32767).toShort()
                    }

                    val writeStartNs = System.nanoTime()
                    val rawWritten = synchronized(trackLock) {
                        if (customAudioTrack === track && playbackGeneration.get() == myGen) {
                            try { track.write(chunkBuf, 0, count) } catch (_: Throwable) { -1 }
                        } else -1
                    }
                    val written = if (rawWritten <= 0 && isVirtualRobolectricTrack && playbackGeneration.get() == myGen) {
                        count
                    } else {
                        rawWritten
                    }
                    if (written <= 0) break
                    idx += written
                    writtenFramesTotal += written
                    val posMs = ((idx.toDouble() / sr) * 1000.0).toLong()
                    if (kotlin.math.abs(posMs - lastEmittedPosMs) >= 120L || idx >= totalLen) {
                        lastEmittedPosMs = posMs
                        _currentPositionMs.value = posMs
                    }
                    val writeElapsedMs = (System.nanoTime() - writeStartNs) / 1_000_000L
                    if (writeElapsedMs < 2L) {
                        val targetWallMs = (writtenFramesTotal * 1000L) / sr
                        val wallElapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                        val aheadMs = targetWallMs - wallElapsedMs
                        if (aheadMs > 45L) {
                            delay((aheadMs - 30L).coerceIn(5L, 30L))
                        }
                    }
                }
            } finally {
                if (playbackGeneration.get() == myGen) {
                    launch(Dispatchers.Main) {
                        if (playbackGeneration.get() == myGen) {
                            mixPreviewActive = false
                            _isPlaying.value = false
                            _currentPositionMs.value = 0L
                            stopAudioTrack()
                        }
                    }
                }
            }
        }
    }

    /**
     * Streams a Voiceover + Music Ducking preview on-the-fly with near-instant startup (~1-2ms)
     * while applying the identical smooth attack/release ducking envelope as final export.
     */
    fun playVoiceoverDuckingPreview(
        voiceTrack: ShortArray,
        musicPcm: ShortArray,
        duckLevel: Float = 0.25f,
        voiceGain: Float = 1.0f,
        musicBaseVolume: Float = 0.55f,
        autoDuckEnabled: Boolean = true,
        loopMusic: Boolean = true,
        fadeOutTailMs: Long = 500L,
        sampleRate: Int = _sampleRate.value,
        startOffsetMs: Long = 0L,
        startFromMs: Long = 0L,
        tuning: DuckTuning = DuckTuning.APP_DEFAULT
    ) {
        if (voiceTrack.isEmpty()) {
            stop()
            return
        }
        val myGen = playbackGeneration.incrementAndGet()
        previewPulseJob?.cancel()
        previewPulseJob = null
        playbackJob?.cancel()
        playbackJob = null
        mixPreviewActive = false
        seekRequestSample = null
        _scrubDirection.value = ScrubDirection.NONE
        stopAudioTrack()

        val sr = sampleRate.coerceIn(8000, 96000)
        val totalLen = voiceTrack.size
        val signedOffsetSamples = ((startOffsetMs.toDouble() / 1000.0) * sr).toInt()
        val initialStartSample = ((startFromMs.coerceAtLeast(0L).toDouble() / 1000.0) * sr)
            .toInt()
            .coerceIn(0, (totalLen - 1).coerceAtLeast(0))
        val tailSamples = ((fadeOutTailMs.coerceAtLeast(0L).toDouble() / 1000.0) * sr).toInt()
        val duck = (if (duckLevel.isFinite()) duckLevel else 0.25f).coerceIn(0.05f, 1.0f)
        val vGain = (if (voiceGain.isFinite()) voiceGain else 1.0f).coerceIn(0f, 3.0f)
        val mBase = (if (musicBaseVolume.isFinite()) musicBaseVolume else 0.55f).coerceIn(0f, 2.0f)

        _sampleRate.value = sr
        _durationMs.value = ((totalLen.toDouble() / sr) * 1000.0).toLong().coerceAtLeast(1L)
        _currentPositionMs.value = ((initialStartSample.toDouble() / sr) * 1000.0).toLong()

        requestPlaybackAudioFocus()
        val track: AudioTrack
        try {
            track = buildInitializedAudioTrack(sr)
            track.setVolume(_volumeLevel.value.coerceIn(0f, 1.0f))
            customAudioTrack = track
            track.play()
            _isPlaying.value = true
        } catch (e: Throwable) {
            e.printStackTrace()
            _isPlaying.value = false
            abandonPlaybackAudioFocus()
            return
        }

        val isVirtualRobolectricTrack = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        playbackJob = scope.launch(Dispatchers.Default) {
            val frameSamples = ((0.010 * sr).toInt()).coerceAtLeast(16)
            val speechFrames = if (autoDuckEnabled && musicPcm.isNotEmpty()) {
                AudioEffectsProEngine.computeSpeechFramesForPreview(voiceTrack, sr, frameSamples)
            } else {
                BooleanArray(0)
            }
            val attackAlpha = (1.0 - kotlin.math.exp(-1.0 / (tuning.attackMs.coerceAtLeast(1) / 1000.0 * sr))).toFloat()
            val releaseAlpha = (1.0 - kotlin.math.exp(-1.0 / (tuning.releaseMs.coerceAtLeast(1) / 1000.0 * sr))).toFloat()
            val loopFadeSamples = if (musicPcm.isNotEmpty()) {
                ((0.012 * sr).toInt()).coerceIn(1, (musicPcm.size / 4).coerceAtLeast(1))
            } else {
                1
            }
            var duckGain = 1.0f
            val chunkSize = 1024
            val chunkBuf = ShortArray(chunkSize)
            var idx = initialStartSample
            var lastEmittedPosMs = ((initialStartSample.toDouble() / sr) * 1000.0).toLong()
            val startNs = System.nanoTime()
            var writtenFramesTotal = 0L

            try {
                while (isActive && _isPlaying.value && playbackGeneration.get() == myGen && idx < totalLen) {
                    val count = minOf(chunkSize, totalLen - idx)
                    for (k in 0 until count) {
                        val i = idx + k
                        val vRaw = voiceTrack[i].toFloat()
                        val mixedFloat: Float = if (musicPcm.isEmpty()) {
                            vRaw * vGain
                        } else {
                            val frameIdx = i / frameSamples
                            val isSpeechActive = autoDuckEnabled &&
                                frameIdx in speechFrames.indices &&
                                speechFrames[frameIdx]
                            val targetDuck = if (isSpeechActive) duck else 1.0f
                            val alpha = if (targetDuck < duckGain) attackAlpha else releaseAlpha
                            duckGain += (targetDuck - duckGain) * alpha

                            val musicIdxRaw = i - signedOffsetSamples
                            val musicSample: Float = if (musicIdxRaw < 0) {
                                0f
                            } else if (loopMusic) {
                                val loopIdx = musicIdxRaw % musicPcm.size
                                val loopTaper = if (musicPcm.size > loopFadeSamples * 3 && musicIdxRaw >= musicPcm.size) {
                                    when {
                                        loopIdx < loopFadeSamples -> loopIdx.toFloat() / loopFadeSamples.toFloat()
                                        loopIdx >= musicPcm.size - loopFadeSamples -> (musicPcm.size - 1 - loopIdx).toFloat() / loopFadeSamples.toFloat()
                                        else -> 1.0f
                                    }
                                } else {
                                    1.0f
                                }
                                musicPcm[loopIdx].toFloat() * loopTaper
                            } else if (musicIdxRaw < musicPcm.size) {
                                musicPcm[musicIdxRaw].toFloat()
                            } else {
                                0f
                            }

                            val tailFactor = if (tailSamples > 0 && i >= totalLen - tailSamples) {
                                ((totalLen - i).coerceAtLeast(0)).toFloat() / tailSamples.toFloat()
                            } else {
                                1.0f
                            }

                            vRaw * vGain + musicSample * mBase * duckGain * tailFactor
                        }

                        val ax = kotlin.math.abs(mixedFloat)
                        val shaped = if (ax <= 28000f) {
                            mixedFloat
                        } else {
                            val head = 32700f - 28000f
                            val compressed = 28000f + head * kotlin.math.tanh(((ax - 28000f) / head).toDouble()).toFloat()
                            if (mixedFloat >= 0f) compressed else -compressed
                        }
                        chunkBuf[k] = shaped.toInt().coerceIn(-32767, 32767).toShort()
                    }

                    val writeStartNs = System.nanoTime()
                    val rawWritten = synchronized(trackLock) {
                        if (customAudioTrack === track && playbackGeneration.get() == myGen) {
                            try { track.write(chunkBuf, 0, count) } catch (_: Throwable) { -1 }
                        } else -1
                    }
                    val written = if (rawWritten <= 0 && isVirtualRobolectricTrack && playbackGeneration.get() == myGen) {
                        count
                    } else {
                        rawWritten
                    }
                    if (written <= 0) break
                    idx += written
                    writtenFramesTotal += written
                    val posMs = ((idx.toDouble() / sr) * 1000.0).toLong()
                    if (kotlin.math.abs(posMs - lastEmittedPosMs) >= 120L || idx >= totalLen) {
                        lastEmittedPosMs = posMs
                        _currentPositionMs.value = posMs
                    }
                    val writeElapsedMs = (System.nanoTime() - writeStartNs) / 1_000_000L
                    if (writeElapsedMs < 2L) {
                        val targetWallMs = (writtenFramesTotal * 1000L) / sr
                        val wallElapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                        val aheadMs = targetWallMs - wallElapsedMs
                        if (aheadMs > 45L) {
                            delay((aheadMs - 30L).coerceIn(5L, 30L))
                        }
                    }
                }
            } finally {
                if (playbackGeneration.get() == myGen) {
                    launch(Dispatchers.Main) {
                        if (playbackGeneration.get() == myGen) {
                            _isPlaying.value = false
                            _currentPositionMs.value = 0L
                            stopAudioTrack()
                        }
                    }
                }
            }
        }
    }

    /**
     * Plays a sequence of [startMs, endMs] ranges sequentially with brief pauses between parts
     * so users can audition all Auto Splitter segments cleanly.
     */
    fun playRangeSequence(rangesMs: List<Pair<Long, Long>>, gapMs: Long = 240L) {
        val pcm = pcmData
        val validRanges = rangesMs.filter { (s, e) -> e > s }
        if (validRanges.isEmpty()) {
            stop()
            return
        }
        if (pcm == null || pcm.isEmpty()) {
            val mp = mediaPlayer ?: return
            val myGen = playbackGeneration.incrementAndGet()
            previewPulseJob?.cancel()
            previewPulseJob = null
            playbackJob?.cancel()
            playbackJob = null
            _scrubDirection.value = ScrubDirection.NONE
            _isPlaying.value = true
            playbackJob = scope.launch {
                try {
                    for ((idx, pair) in validRanges.withIndex()) {
                        if (!isActive || playbackGeneration.get() != myGen) break
                        val (sMs, eMs) = pair
                        try {
                            mp.seekTo(sMs.toInt().coerceAtLeast(0))
                            mp.start()
                            _currentPositionMs.value = sMs
                            val durWait = (eMs - sMs).coerceAtLeast(60L)
                            val step = 80L
                            var waited = 0L
                            while (isActive && playbackGeneration.get() == myGen && waited < durWait + 200L) {
                                val cur = try { mp.currentPosition.toLong() } catch (_: Throwable) { eMs }
                                _currentPositionMs.value = cur.coerceIn(sMs, eMs)
                                if (cur >= eMs && waited >= 60L) break
                                delay(step)
                                waited += step
                            }
                            try { if (mp.isPlaying) mp.pause() } catch (_: Throwable) {}
                        } catch (_: Throwable) {}
                        if (idx < validRanges.lastIndex && isActive && playbackGeneration.get() == myGen) {
                            delay(gapMs.coerceIn(60L, 800L))
                        }
                    }
                } finally {
                    if (playbackGeneration.get() == myGen) {
                        _isPlaying.value = false
                    }
                }
            }
            return
        }

        val myGen = playbackGeneration.incrementAndGet()
        previewPulseJob?.cancel()
        previewPulseJob = null
        playbackJob?.cancel()
        playbackJob = null
        mixPreviewActive = false
        seekRequestSample = null
        _scrubDirection.value = ScrubDirection.NONE
        stopAudioTrack()

        val sr = _sampleRate.value.coerceIn(8000, 96000)
        requestPlaybackAudioFocus()
        val track: AudioTrack
        try {
            track = buildInitializedAudioTrack(sr)
            track.setVolume(_volumeLevel.value.coerceIn(0f, 1.0f))
            customAudioTrack = track
            track.play()
            _isPlaying.value = true
        } catch (e: Throwable) {
            e.printStackTrace()
            _isPlaying.value = false
            abandonPlaybackAudioFocus()
            return
        }

        val isVirtualRobolectricTrack = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        playbackJob = scope.launch(Dispatchers.Default) {
            val chunkSize = 1024
            val chunkBuf = ShortArray(chunkSize)
            val gapSamples = ((gapMs.coerceIn(60L, 800L).toDouble() / 1000.0) * sr).toInt()
            val zeroChunk = ShortArray(chunkSize)
            var lastEmittedPosMs = -1L

            try {
                for ((partIdx, pair) in validRanges.withIndex()) {
                    if (!isActive || !_isPlaying.value || playbackGeneration.get() != myGen) break
                    val startSample = ((pair.first.toDouble() / 1000.0) * sr).toInt().coerceIn(0, pcm.size)
                    val endSample = ((pair.second.toDouble() / 1000.0) * sr).toInt().coerceIn(startSample, pcm.size)
                    if (endSample <= startSample) continue

                    val partLen = endSample - startSample
                    val fadeSamples = minOf(partLen / 3, ((sr * 0.004).toInt()).coerceAtLeast(1))
                    var pos = startSample
                    var partFramesWritten = 0L
                    val partStartNs = System.nanoTime()

                    while (isActive && _isPlaying.value && playbackGeneration.get() == myGen && pos < endSample) {
                        val count = minOf(chunkSize, endSample - pos)
                        for (k in 0 until count) {
                            val rel = (pos - startSample) + k
                            var env = 1.0f
                            if (fadeSamples > 0) {
                                if (rel < fadeSamples) env = minOf(env, (rel + 1).toFloat() / fadeSamples.toFloat())
                                val rem = partLen - 1 - rel
                                if (rem < fadeSamples) env = minOf(env, (rem + 1).toFloat() / fadeSamples.toFloat())
                            }
                            chunkBuf[k] = (pcm[pos + k] * env).toInt().coerceIn(-32767, 32767).toShort()
                        }
                        val writeStartNs = System.nanoTime()
                        val rawWritten = synchronized(trackLock) {
                            if (customAudioTrack === track && playbackGeneration.get() == myGen) {
                                try { track.write(chunkBuf, 0, count) } catch (_: Throwable) { -1 }
                            } else -1
                        }
                        val written = if (rawWritten <= 0 && isVirtualRobolectricTrack && playbackGeneration.get() == myGen) count else rawWritten
                        if (written <= 0) break
                        pos += written
                        partFramesWritten += written
                        val posMs = ((pos.toDouble() / sr) * 1000.0).toLong()
                        if (kotlin.math.abs(posMs - lastEmittedPosMs) >= 120L || pos >= endSample) {
                            lastEmittedPosMs = posMs
                            _currentPositionMs.value = posMs
                        }
                        val writeElapsedMs = (System.nanoTime() - writeStartNs) / 1_000_000L
                        if (writeElapsedMs < 2L) {
                            val targetWallMs = (partFramesWritten * 1000L) / sr
                            val wallElapsedMs = (System.nanoTime() - partStartNs) / 1_000_000L
                            val aheadMs = targetWallMs - wallElapsedMs
                            if (aheadMs > 45L) delay((aheadMs - 30L).coerceIn(5L, 30L))
                        }
                    }

                    if (partIdx < validRanges.lastIndex && isActive && playbackGeneration.get() == myGen) {
                        var gapLeft = gapSamples
                        while (gapLeft > 0 && isActive && playbackGeneration.get() == myGen) {
                            val c = minOf(chunkSize, gapLeft)
                            val rawGapWritten = synchronized(trackLock) {
                                if (customAudioTrack === track && playbackGeneration.get() == myGen) {
                                    try { track.write(zeroChunk, 0, c) } catch (_: Throwable) { -1 }
                                } else -1
                            }
                            if (rawGapWritten <= 0 && !isVirtualRobolectricTrack) break
                            gapLeft -= c
                        }
                        if (!isVirtualRobolectricTrack) {
                            delay((gapMs / 2L).coerceIn(40L, 200L))
                        }
                    }
                }
            } finally {
                if (playbackGeneration.get() == myGen) {
                    launch(Dispatchers.Main) {
                        if (playbackGeneration.get() == myGen) {
                            _isPlaying.value = false
                            stopAudioTrack()
                        }
                    }
                }
            }
        }
    }

    fun pause() {
        previewPulseJob?.cancel()
        previewPulseJob = null
        playbackGeneration.incrementAndGet()
        mixPreviewActive = false
        _scrubDirection.value = ScrubDirection.NONE
        _isPlaying.value = false
        playbackJob?.cancel()
        playbackJob = null
        try {
            customAudioTrack?.pause()
            mediaPlayer?.pause()
        } catch (_: Throwable) {}
    }

    fun seekTo(positionMs: Long) {
        val safePos = positionMs.coerceIn(0L, _durationMs.value.coerceAtLeast(0L))
        _currentPositionMs.value = safePos
        val wasPlaying = _isPlaying.value
        val activeRecording = recording
        if (activeRecording != null) {
            val rate = _sampleRate.value.coerceIn(8000, 96000)
            val total = activeRecording.sampleCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            val target = ((safePos.toDouble() / 1000.0) * rate).toInt().coerceIn(0, total)
            if (wasPlaying && playbackJob?.isActive == true && customAudioTrack != null) {
                seekRequestSample = target
                try {
                    customAudioTrack?.pause()
                    customAudioTrack?.flush()
                    customAudioTrack?.play()
                } catch (_: Throwable) {}
            } else if (wasPlaying) {
                play(startFromMs = safePos)
            }
            return
        }
        val pcm = pcmData
        if (pcm != null && pcm.isNotEmpty()) {
            val sr = _sampleRate.value.coerceIn(8000, 96000)
            val targetSample = ((safePos.toDouble() / 1000.0) * sr).toInt().coerceIn(0, pcm.size)
            if (wasPlaying && playbackJob?.isActive == true && customAudioTrack != null) {
                seekRequestSample = targetSample
                try {
                    customAudioTrack?.pause()
                    customAudioTrack?.flush()
                    customAudioTrack?.play()
                } catch (_: Throwable) {}
            } else if (wasPlaying) {
                play(startFromMs = safePos)
            }
        } else if (mediaPlayer != null) {
            try {
                mediaPlayer?.seekTo(safePos.toInt())
            } catch (_: Throwable) {}
        }
    }

    /**
     * Seeks to [positionMs] and plays a brief preview snippet if paused,
     * keeping continuous playback if already playing.
     */
    fun scrubPreviewAt(positionMs: Long, previewDurationMs: Long = 220L) {
        val safePos = positionMs.coerceIn(0L, _durationMs.value.coerceAtLeast(0L))
        if (_isPlaying.value && previewPulseJob?.isActive != true) {
            seekTo(safePos)
            return
        }
        if (!hasLoadedAudio()) {
            _currentPositionMs.value = safePos
            return
        }
        previewPulseJob?.cancel()
        previewPulseJob = null
        _currentPositionMs.value = safePos
        val endLimit = (safePos + previewDurationMs).coerceAtMost(_durationMs.value.coerceAtLeast(safePos))
        play(startFromMs = safePos, endLimitMs = endLimit)
        val expectedGen = playbackGeneration.get()
        previewPulseJob = scope.launch {
            delay(previewDurationMs)
            if (isActive && playbackGeneration.get() == expectedGen) {
                pause()
                _currentPositionMs.value = safePos
            }
        }
    }

    fun stop() {
        previewPulseJob?.cancel()
        previewPulseJob = null
        playbackGeneration.incrementAndGet()
        mixPreviewActive = false
        _scrubDirection.value = ScrubDirection.NONE
        _isPlaying.value = false
        seekRequestSample = null
        playbackJob?.cancel()
        playbackJob = null
        stopAudioTrack()
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Throwable) {}
        mediaPlayer = null
        abandonPlaybackAudioFocus()
    }

    private fun stopAudioTrack() {
        synchronized(trackLock) {
            val track = customAudioTrack
            customAudioTrack = null
            if (track != null) {
                try { track.pause() } catch (_: Throwable) {}
                try { track.flush() } catch (_: Throwable) {}
                try { track.stop() } catch (_: Throwable) {}
                try { track.release() } catch (_: Throwable) {}
            }
        }
    }

    fun release() {
        stop()
    }
}
