package com.example.video

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.view.SurfaceHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.atomic.AtomicLong

class VideoPlayerManager(private val context: Context) {

    private val scope = CoroutineScope(Dispatchers.Main)
    private var mediaPlayer: MediaPlayer? = null
    private var pollJob: Job? = null
    private var rangeSequenceJob: Job? = null
    private var previewPulseJob: Job? = null
    private var surfaceHolder: SurfaceHolder? = null
    private var currentUri: Uri? = null
    private var isPrepared: Boolean = false
    private var hasPendingPlay: Boolean = false
    private var pendingStartMs: Long? = null
    private var pendingEndLimitMs: Long? = null
    private var pendingRangeSequence: List<Pair<Long, Long>>? = null
    private val loadGeneration = AtomicLong(0L)

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(8000L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _isPreparedDuration = MutableStateFlow(false)
    val isPreparedDuration: StateFlow<Boolean> = _isPreparedDuration.asStateFlow()

    private val _videoAspectRatio = MutableStateFlow(1.0f)
    val videoAspectRatio: StateFlow<Float> = _videoAspectRatio.asStateFlow()

    fun hasLoadedSource(): Boolean = mediaPlayer != null && currentUri != null

    fun currentLoadedUri(): Uri? = currentUri

    fun updateDurationHint(hintMs: Long) {
        if (!_isPreparedDuration.value && hintMs > 0L) {
            _durationMs.value = hintMs.coerceAtLeast(1000L)
        }
    }

    fun attachSurface(holder: SurfaceHolder) {
        surfaceHolder = holder
        try {
            mediaPlayer?.setDisplay(holder)
        } catch (_: Exception) {}
    }

    fun detachSurface(holder: SurfaceHolder) {
        if (surfaceHolder === holder) {
            surfaceHolder = null
            try {
                mediaPlayer?.setDisplay(null)
            } catch (_: Exception) {}
        }
    }

    fun loadUri(uri: Uri, autoPlay: Boolean = false, onPrepared: () -> Unit = {}) {
        stop()
        currentUri = uri
        val myGen = loadGeneration.incrementAndGet()
        hasPendingPlay = autoPlay
        pendingStartMs = if (autoPlay) 0L else null
        pendingEndLimitMs = null
        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                val path = uri.path
                if (uri.scheme == "file" && !path.isNullOrBlank()) {
                    val file = File(path)
                    if (file.exists() && file.canRead()) {
                        FileInputStream(file).use { fis ->
                            setDataSource(fis.fd)
                        }
                    } else {
                        setDataSource(context, uri)
                    }
                } else {
                    setDataSource(context, uri)
                }
                surfaceHolder?.let {
                    try { setDisplay(it) } catch (_: Exception) {}
                }
                setOnPreparedListener { mp ->
                    if (loadGeneration.get() != myGen) return@setOnPreparedListener
                    isPrepared = true
                    _durationMs.value = mp.duration.toLong().coerceAtLeast(1000L)
                    _isPreparedDuration.value = true
                    val w = mp.videoWidth
                    val h = mp.videoHeight
                    if (w > 0 && h > 0) {
                        _videoAspectRatio.value = w.toFloat() / h.toFloat()
                    }
                    onPrepared()
                    if (hasPendingPlay) {
                        val seq = pendingRangeSequence
                        val s = pendingStartMs
                        val e = pendingEndLimitMs
                        hasPendingPlay = false
                        pendingRangeSequence = null
                        pendingStartMs = null
                        pendingEndLimitMs = null
                        if (!seq.isNullOrEmpty()) {
                            playRangeSequence(seq)
                        } else {
                            play(startMs = s, endLimitMs = e)
                        }
                    }
                }
                setOnCompletionListener {
                    if (loadGeneration.get() != myGen) return@setOnCompletionListener
                    _isPlaying.value = false
                    _currentPositionMs.value = 0L
                }
                setOnErrorListener { _, _, _ ->
                    if (loadGeneration.get() == myGen) {
                        isPrepared = false
                        hasPendingPlay = false
                        _isPlaying.value = false
                    }
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            isPrepared = false
            hasPendingPlay = false
            mediaPlayer = null
        }
    }

    fun play(startMs: Long? = null, endLimitMs: Long? = null) {
        val mp = mediaPlayer ?: return
        if (!isPrepared) {
            hasPendingPlay = true
            pendingStartMs = startMs
            pendingEndLimitMs = endLimitMs
            return
        }
        hasPendingPlay = false
        previewPulseJob?.cancel()
        previewPulseJob = null
        rangeSequenceJob?.cancel()
        rangeSequenceJob = null
        val requestedStart = startMs?.coerceAtLeast(0L)
        if (requestedStart != null && endLimitMs != null && endLimitMs <= requestedStart) {
            _isPlaying.value = false
            return
        }
        try {
            if (requestedStart != null) {
                mp.seekTo(requestedStart.toInt())
                _currentPositionMs.value = requestedStart
            }
            surfaceHolder?.let { holder ->
                if (holder.surface?.isValid == true) {
                    try { mp.setDisplay(holder) } catch (_: Exception) {}
                }
            }
            mp.start()
            _isPlaying.value = true
        } catch (e: Exception) {
            e.printStackTrace()
            _isPlaying.value = false
            return
        }

        val myLoadGen = loadGeneration.get()
        val playWallStartMs = System.currentTimeMillis()
        pollJob?.cancel()
        pollJob = scope.launch {
            var lastEmittedPosMs = _currentPositionMs.value
            var stalledMs = 0L
            while (isActive && loadGeneration.get() == myLoadGen) {
                val elapsedSinceStart = System.currentTimeMillis() - playWallStartMs
                val activePlaying = try { mp.isPlaying } catch (_: Exception) { false }
                if (!activePlaying) {
                    // A player that is filling its buffer reports isPlaying false for a moment. Clearing
                    // the flag there left the video playing while the button still said Play, so the
                    // completion listener is the only thing that ends playback now; a stall only stops
                    // this loop, it does not change the state.
                    if (elapsedSinceStart < 250L || stalledMs < 5000L) {
                        stalledMs += 100L
                        delay(100L)
                        continue
                    }
                    break
                }
                stalledMs = 0L
                val pos = try { mp.currentPosition.toLong() } catch (_: Exception) { break }
                val effectivePos = if (requestedStart != null && elapsedSinceStart < 220L && pos < requestedStart) {
                    requestedStart
                } else {
                    pos
                }
                if (endLimitMs != null && effectivePos >= endLimitMs && elapsedSinceStart >= 90L) {
                    _currentPositionMs.value = endLimitMs
                    try { mp.pause() } catch (_: Exception) {}
                    _isPlaying.value = false
                    break
                }
                if (kotlin.math.abs(effectivePos - lastEmittedPosMs) >= 100L) {
                    lastEmittedPosMs = effectivePos
                    _currentPositionMs.value = effectivePos
                }
                val nearEnd = endLimitMs != null && (endLimitMs - effectivePos) in 1L..300L
                delay(if (nearEnd) 40L else 100L)
            }
        }
    }

    /**
     * Auditions multiple video split segments [startMs, endMs] sequentially with brief pauses
     * so users hear & verify every derived split range accurately.
     */
    fun playRangeSequence(rangesMs: List<Pair<Long, Long>>, gapMs: Long = 220L) {
        val valid = rangesMs.filter { (s, e) -> e > s }
        if (valid.isEmpty()) {
            pause()
            return
        }
        val mp = mediaPlayer ?: run {
            _isPlaying.value = false
            return
        }
        rangeSequenceJob?.cancel()
        rangeSequenceJob = null
        pollJob?.cancel()
        pollJob = null
        previewPulseJob?.cancel()
        previewPulseJob = null
        hasPendingPlay = false

        val myLoadGen = loadGeneration.get()
        if (!isPrepared) {
            hasPendingPlay = true
            pendingRangeSequence = valid
            pendingStartMs = valid.first().first
            pendingEndLimitMs = valid.first().second
            return
        }

        _isPlaying.value = true
        rangeSequenceJob = scope.launch {
            try {
                for ((idx, pair) in valid.withIndex()) {
                    if (!isActive || loadGeneration.get() != myLoadGen) break
                    val (sMs, eMs) = pair
                    val partDur = (eMs - sMs).coerceAtLeast(80L)
                    try {
                        mp.seekTo(sMs.toInt().coerceAtLeast(0))
                        surfaceHolder?.let { holder ->
                            if (holder.surface?.isValid == true) {
                                try { mp.setDisplay(holder) } catch (_: Exception) {}
                            }
                        }
                        mp.start()
                        _isPlaying.value = true
                        _currentPositionMs.value = sMs
                    } catch (_: Exception) {
                        break
                    }

                    val partWallStart = System.currentTimeMillis()
                    while (isActive && loadGeneration.get() == myLoadGen) {
                        val elapsed = System.currentTimeMillis() - partWallStart
                        val isNowPlaying = try { mp.isPlaying } catch (_: Exception) { false }
                        val pos = try { mp.currentPosition.toLong() } catch (_: Exception) { eMs }
                        val safeS = sMs.coerceAtLeast(0L)
                    val safeE = maxOf(safeS, eMs)
                    val clamped = pos.coerceIn(safeS, safeE)
                        _currentPositionMs.value = clamped
                        if ((pos >= eMs && elapsed >= 120L) || (!isNowPlaying && elapsed >= 280L) || elapsed >= partDur + 1200L) {
                            break
                        }
                        delay(55L)
                    }
                    try {
                        if (mp.isPlaying) mp.pause()
                    } catch (_: Exception) {}
                    if (idx < valid.lastIndex && isActive && loadGeneration.get() == myLoadGen) {
                        delay(gapMs.coerceIn(60L, 800L))
                    }
                }
            } finally {
                if (loadGeneration.get() == myLoadGen) {
                    _isPlaying.value = false
                }
            }
        }
    }

    fun pause() {
        hasPendingPlay = false
        _isPlaying.value = false
        rangeSequenceJob?.cancel()
        rangeSequenceJob = null
        pollJob?.cancel()
        pollJob = null
        previewPulseJob?.cancel()
        previewPulseJob = null
        if (isPrepared) {
            // Pause the player whatever it reports: a buffering player says isPlaying false and was
            // being left running, which started the video again on its own a moment later.
            try {
                mediaPlayer?.pause()
            } catch (_: Exception) {}
        }
    }

    fun seekTo(positionMs: Long) {
        val maxDur = _durationMs.value.coerceAtLeast(positionMs.coerceAtLeast(1000L).let {
            if (_isPreparedDuration.value) _durationMs.value else maxOf(_durationMs.value, positionMs)
        })
        val safe = positionMs.coerceIn(0L, maxDur)
        _currentPositionMs.value = safe
        if (isPrepared) {
            try {
                mediaPlayer?.seekTo(safe.toInt())
            } catch (_: Exception) {}
        }
    }

    /**
     * Seeks to [positionMs] and plays a brief preview snippet if paused,
     * or seeks smoothly if already playing.
     */
    fun scrubPreviewAt(positionMs: Long, previewDurationMs: Long = 220L) {
        val maxDur = if (_isPreparedDuration.value) _durationMs.value else maxOf(_durationMs.value, positionMs)
        val safe = positionMs.coerceIn(0L, maxDur.coerceAtLeast(0L))
        if (_isPlaying.value && previewPulseJob?.isActive != true) {
            seekTo(safe)
            return
        }
        val mp = mediaPlayer
        if (mp == null || !isPrepared) {
            _currentPositionMs.value = safe
            return
        }
        previewPulseJob?.cancel()
        val myLoadGen = loadGeneration.get()
        val endLimit = (safe + previewDurationMs).coerceAtMost(maxDur.coerceAtLeast(safe))
        play(startMs = safe, endLimitMs = endLimit)
        previewPulseJob = scope.launch {
            delay(previewDurationMs)
            if (isActive && loadGeneration.get() == myLoadGen && _isPlaying.value) {
                pause()
                seekTo(safe)
            }
        }
    }

    fun setMute(muted: Boolean) {
        val volume = if (muted) 0f else 1f
        try {
            mediaPlayer?.setVolume(volume, volume)
        } catch (_: Exception) {}
    }

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        _playbackSpeed.value = clamped
        if (isPrepared && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            try {
                val mp = mediaPlayer ?: return
                val params = mp.playbackParams
                params.speed = clamped
                mp.playbackParams = params
            } catch (_: Exception) {}
        }
    }

    fun stop() {
        loadGeneration.incrementAndGet()
        isPrepared = false
        hasPendingPlay = false
        pendingStartMs = null
        pendingEndLimitMs = null
        pendingRangeSequence = null
        _isPlaying.value = false
        _isPreparedDuration.value = false
        rangeSequenceJob?.cancel()
        rangeSequenceJob = null
        pollJob?.cancel()
        pollJob = null
        previewPulseJob?.cancel()
        previewPulseJob = null
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {}
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
    }

    fun release() {
        stop()
        currentUri = null
        surfaceHolder = null
    }
}
