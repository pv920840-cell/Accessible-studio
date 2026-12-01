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
    private var previewPulseJob: Job? = null
    private var surfaceHolder: SurfaceHolder? = null
    private var currentUri: Uri? = null
    private var isPrepared: Boolean = false
    private var hasPendingPlay: Boolean = false
    private var pendingStartMs: Long? = null
    private var pendingEndLimitMs: Long? = null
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
                        val s = pendingStartMs
                        val e = pendingEndLimitMs
                        hasPendingPlay = false
                        pendingStartMs = null
                        pendingEndLimitMs = null
                        play(startMs = s, endLimitMs = e)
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
        try {
            if (startMs != null) {
                mp.seekTo(startMs.toInt().coerceAtLeast(0))
                _currentPositionMs.value = startMs.coerceAtLeast(0L)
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

        pollJob?.cancel()
        pollJob = scope.launch {
            var lastEmittedPosMs = _currentPositionMs.value
            while (isActive) {
                val activePlaying = try { mp.isPlaying } catch (_: Exception) { false }
                if (!activePlaying) break
                val pos = try { mp.currentPosition.toLong() } catch (_: Exception) { break }
                if (endLimitMs != null && pos >= endLimitMs) {
                    _currentPositionMs.value = pos
                    try { mp.pause() } catch (_: Exception) {}
                    _isPlaying.value = false
                    break
                }
                if (kotlin.math.abs(pos - lastEmittedPosMs) >= 120L) {
                    lastEmittedPosMs = pos
                    _currentPositionMs.value = pos
                }
                val nearEnd = endLimitMs != null && (endLimitMs - pos) in 1L..300L
                delay(if (nearEnd) 45L else 120L)
            }
            _isPlaying.value = false
        }
    }

    fun pause() {
        hasPendingPlay = false
        _isPlaying.value = false
        pollJob?.cancel()
        pollJob = null
        if (isPrepared) {
            try {
                if (mediaPlayer?.isPlaying == true) {
                    mediaPlayer?.pause()
                }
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
        val endLimit = (safe + previewDurationMs).coerceAtMost(maxDur.coerceAtLeast(safe))
        play(startMs = safe, endLimitMs = endLimit)
        previewPulseJob = scope.launch {
            delay(previewDurationMs)
            pause()
            seekTo(safe)
        }
    }

    fun setMute(muted: Boolean) {
        val volume = if (muted) 0f else 1f
        try {
            mediaPlayer?.setVolume(volume, volume)
        } catch (_: Exception) {}
    }

    fun stop() {
        loadGeneration.incrementAndGet()
        isPrepared = false
        hasPendingPlay = false
        pendingStartMs = null
        pendingEndLimitMs = null
        _isPlaying.value = false
        _isPreparedDuration.value = false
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
