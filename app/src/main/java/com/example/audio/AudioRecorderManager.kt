package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.os.Build
import com.example.data.RecordingAudioSource
import com.example.data.StudioPreferences
import com.example.data.StudioSettingsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class RecordedAudioResult(
    val studioPcm: ShortArray,
    val rawHardwarePcm: ShortArray,
    val hardwareSampleRateHz: Int,
    val channelCount: Int,
    val resolvedConfig: ResolvedRecordingConfig
)

class AudioRecorderManager(private val context: Context) {

    @Volatile
    var sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
        private set

    private var audioRecord: AudioRecord? = null
    private var recordJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default)

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _recordedDurationMs = MutableStateFlow(0L)
    val recordedDurationMs: StateFlow<Long> = _recordedDurationMs.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    // Level & Clipping Telemetry
    private val _isTooLoudWarning = MutableStateFlow(false)
    val isTooLoudWarning: StateFlow<Boolean> = _isTooLoudWarning.asStateFlow()

    private var configuredSettings: StudioSettingsState = try {
        StudioPreferences.loadSettings(context)
    } catch (_: Throwable) {
        StudioSettingsState()
    }

    private val _resolvedConfig = MutableStateFlow(RecordingConfigValidator.resolve(configuredSettings))
    val resolvedConfig: StateFlow<ResolvedRecordingConfig> = _resolvedConfig.asStateFlow()

    // Configurable Mic Parameters
    var bufferSizeOption: Int = 2048 // 1024, 2048, 4096 (Default 2048)
    var autoGainEnabled: Boolean = configuredSettings.recordingAutoGainEnabled
    var micGainVolume: Float = configuredSettings.recordingInputGain // 0.25f to 2.0f

    @Volatile
    private var activeHardwareSampleRateHz: Int = StudioAudioProcessor.SAMPLE_RATE

    @Volatile
    private var activeChannelCount: Int = 1

    private val streamLock = Any()
    private val recordedByteStream = ByteArrayOutputStream()

    // ---- The take on disk, and the controls that go with it --------------------------------

    private val _peakSample = MutableStateFlow(0)
    val peakSample: StateFlow<Int> = _peakSample.asStateFlow()

    private val _markers = MutableStateFlow<List<Long>>(emptyList())
    val markers: StateFlow<List<Long>> = _markers.asStateFlow()

    /** The file a take was saved to when it grew too big to hold in memory. */
    var lastLongTakeFile: File? = null
        private set

    /** The level the take may reach before he is warned once, in dBFS. */
    var peakCeilingDbfs: Float = try {
        StudioPreferences.loadRecordingPeakCeilingDbfs(context)
    } catch (_: Throwable) {
        -6f
    }

    /** Which microphone he chose: the phone's own, a wired headset or a Bluetooth headset. */
    var selectedMicKey: String = try {
        StudioPreferences.loadRecordingMicDevice(context)
    } catch (_: Throwable) {
        RecordingTakeStore.MIC_BUILTIN
    }

    private var take: RecordingTakeFile? = null
    private var takeBytesWritten = 0L
    private var takeOutgrewMemory = false
    private var peakCeilingWarned = false
    private var takePausedByCall = false
    private var audioRecordingCallback: AudioManager.AudioRecordingCallback? = null
    private var bluetoothRouteInUse = false

    fun applySettings(settings: StudioSettingsState) {
        configuredSettings = settings
        autoGainEnabled = settings.recordingAutoGainEnabled
        micGainVolume = StudioPreferences.normalizeInputGain(settings.recordingInputGain)
        val resolved = RecordingConfigValidator.resolve(settings)
        _resolvedConfig.value = resolved
        if (!_isRecording.value) {
            sampleRate = resolved.sampleRateHz
        }
    }

    @SuppressLint("MissingPermission")
    private fun tryOpenAudioRecord(
        resolved: ResolvedRecordingConfig
    ): Triple<AudioRecord, ResolvedRecordingConfig, Int>? {
        val sources = RecordingConfigValidator.sourceFallbackChain(resolved.audioSource)
        val channelCandidates = if (resolved.channelCount >= 2) {
            listOf(2 to AudioFormat.CHANNEL_IN_STEREO, 1 to AudioFormat.CHANNEL_IN_MONO)
        } else {
            listOf(1 to AudioFormat.CHANNEL_IN_MONO)
        }
        val rateCandidates = listOf(resolved.sampleRateHz, 44100, 48000, 22050, 16000).distinct()

        for ((chCount, chMask) in channelCandidates) {
            for (rate in rateCandidates) {
                val minBuf = try {
                    AudioRecord.getMinBufferSize(rate, chMask, AudioFormat.ENCODING_PCM_16BIT)
                } catch (_: Throwable) {
                    AudioRecord.ERROR_BAD_VALUE
                }
                if (minBuf <= 0) continue

                val hardwareBufferSize = kotlin.math.max(minBuf * 2, bufferSizeOption * chCount * 2)
                for (source in sources) {
                    var candidate: AudioRecord? = null
                    try {
                        candidate = AudioRecord(
                            source.androidSource,
                            rate,
                            chMask,
                            AudioFormat.ENCODING_PCM_16BIT,
                            hardwareBufferSize
                        )
                        if (candidate.state == AudioRecord.STATE_INITIALIZED) {
                            val notes = resolved.fallbackNotes.toMutableList()
                            if (source != resolved.audioSource) {
                                notes.add("${resolved.audioSource.label} source fell back to ${source.label}.")
                            }
                            if (chCount != resolved.channelCount) {
                                notes.add("Stereo channel fell back to Mono.")
                            }
                            if (rate != resolved.sampleRateHz) {
                                notes.add("Sample rate ${resolved.sampleRateHz} Hz fell back to $rate Hz.")
                            }
                            val updatedResolved = resolved.copy(
                                sampleRateHz = rate,
                                channelCount = chCount,
                                channelMask = chMask,
                                audioSource = source,
                                minBufferBytes = minBuf,
                                fallbackNotes = notes.distinct()
                            )
                            return Triple(candidate, updatedResolved, hardwareBufferSize)
                        } else {
                            candidate.release()
                        }
                    } catch (_: Throwable) {
                        try {
                            candidate?.release()
                        } catch (_: Throwable) {}
                    }
                }
            }
        }
        return null
    }

    private fun launchReadLoop(effectiveResolved: ResolvedRecordingConfig, targetStreamRateHz: Int) {
        recordJob?.cancel()
        recordJob = scope.launch {
            val frameSamples = bufferSizeOption.coerceAtLeast(512)
            val chCount = effectiveResolved.channelCount.coerceIn(1, 2)
            val buffer = ShortArray(frameSamples * chCount)
            val segRateHz = effectiveResolved.sampleRateHz.coerceAtLeast(8000)
            val safeTargetRateHz = targetStreamRateHz.coerceAtLeast(8000)

            var runningAgcGain = 1.0f
            var lastJournalAtMs = 0L

            while (isActive && _isRecording.value && !_isPaused.value) {
                val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                if (read > 0) {
                    val validFrames = if (chCount == 2) read / 2 else read
                    if (validFrames <= 0) continue

                    var maxAmp = 0
                    for (f in 0 until validFrames) {
                        val sampleVal = if (chCount == 2) {
                            (buffer[f * 2].toInt() + buffer[f * 2 + 1].toInt()) / 2
                        } else {
                            buffer[f].toInt()
                        }
                        val a = kotlin.math.abs(sampleVal)
                        if (a > maxAmp) maxAmp = a
                    }

                    if (autoGainEnabled) {
                        if (maxAmp > 28000) {
                            val target = 26000f / maxAmp.toFloat()
                            runningAgcGain = (runningAgcGain * 0.7f) + (target * 0.3f)
                            _isTooLoudWarning.value = true
                        } else if (maxAmp in 301..5999) {
                            runningAgcGain = kotlin.math.min(1.4f, runningAgcGain + 0.02f)
                            _isTooLoudWarning.value = false
                        } else {
                            runningAgcGain = (runningAgcGain * 0.98f) + (1.0f * 0.02f)
                            _isTooLoudWarning.value = false
                        }
                    } else {
                        runningAgcGain = 1.0f
                        _isTooLoudWarning.value = (maxAmp >= 31500)
                    }

                    val effectiveGain = runningAgcGain * micGainVolume
                    val monoChunk = ShortArray(validFrames) { f ->
                        val rawSample = if (chCount == 2) {
                            (buffer[f * 2].toFloat() + buffer[f * 2 + 1].toFloat()) * 0.5f
                        } else {
                            buffer[f].toFloat()
                        }
                        var scaled = rawSample * effectiveGain
                        if (kotlin.math.abs(scaled) > 30000f) {
                            val excess = kotlin.math.abs(scaled) - 30000f
                            val limited = 30000f + (kotlin.math.atan(excess / 2500f) * 1500f)
                            scaled = if (scaled > 0) limited else -limited
                        }
                        scaled.toInt().coerceIn(-32767, 32767).toShort()
                    }
                    val alignedChunk = if (segRateHz != safeTargetRateHz) {
                        resampleLinear(monoChunk, segRateHz, safeTargetRateHz)
                    } else {
                        monoChunk
                    }
                    val outBytes = ByteArray(alignedChunk.size * 2)
                    ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(alignedChunk)

                    // The sound goes to the phone's storage as well, so nothing can take the take away.
                    val runningTake = take
                    if (runningTake != null) {
                        try { runningTake.append(outBytes, outBytes.size) } catch (_: Throwable) {}
                    }
                    takeBytesWritten += outBytes.size.toLong()
                    if (!takeOutgrewMemory) {
                        synchronized(streamLock) {
                            recordedByteStream.write(outBytes, 0, outBytes.size)
                        }
                        if (!hasMemoryRoomForMore()) {
                            takeOutgrewMemory = true
                            synchronized(streamLock) { recordedByteStream.reset() }
                            speak("This take has outgrown the memory the app can hold, so from here it is written to the phone only. It is saved as a file when the take stops.")
                        }
                    }
                    if (maxAmp > _peakSample.value) {
                        _peakSample.value = maxAmp
                        if (!peakCeilingWarned) {
                            val peakDb = 20.0 * kotlin.math.log10(maxAmp.coerceAtLeast(1) / 32767.0)
                            if (peakDb >= peakCeilingDbfs) {
                                peakCeilingWarned = true
                                speak("Too loud. The peak of the take reached ${spokenDbfs(peakDb)}, past the ceiling of ${spokenDbfs(peakCeilingDbfs.toDouble())}.")
                            }
                        }
                    }
                    val loopNowMs = android.os.SystemClock.elapsedRealtime()
                    if (runningTake != null && loopNowMs - lastJournalAtMs >= 5000L) {
                        lastJournalAtMs = loopNowMs
                        try { runningTake.flushToDisk(_peakSample.value, _markers.value) } catch (_: Throwable) {}
                    }
                    _amplitude.value = (maxAmp.toFloat() / 32767f).coerceIn(0f, 1f)
                    _recordedDurationMs.value = (takeBytesWritten / 2L) * 1000L / safeTargetRateHz
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startRecording(onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (_isRecording.value) return

        try {
            val syncedSettings = configuredSettings.copy(
                recordingAutoGainEnabled = autoGainEnabled,
                recordingInputGain = StudioPreferences.normalizeInputGain(micGainVolume)
            )
            val initialResolved = RecordingConfigValidator.resolve(syncedSettings)
            val opened = tryOpenAudioRecord(initialResolved)

            if (opened == null) {
                onError("Could not initialize microphone recorder with device audio inputs.")
                return
            }

            val (recordInstance, effectiveResolved, _) = opened
            audioRecord = recordInstance
            _resolvedConfig.value = effectiveResolved
            activeHardwareSampleRateHz = effectiveResolved.sampleRateHz
            activeChannelCount = effectiveResolved.channelCount
            sampleRate = effectiveResolved.sampleRateHz

            audioRecord?.startRecording()
            val micNote = applySelectedMic(recordInstance)
            _isRecording.value = true
            _isPaused.value = false
            _recordedDurationMs.value = 0L
            _isTooLoudWarning.value = false
            _peakSample.value = 0
            _markers.value = emptyList()
            peakCeilingWarned = false
            takePausedByCall = false
            takeBytesWritten = 0L
            takeOutgrewMemory = false
            lastLongTakeFile = null
            synchronized(streamLock) {
                recordedByteStream.reset()
            }

            startTakeMirror(effectiveResolved)
            registerCallWatcher()
            RecordingKeepAliveService.start(context)
            if (micNote != null) speak(micNote)

            launchReadLoop(effectiveResolved, activeHardwareSampleRateHz)
            onSuccess()
        } catch (e: Exception) {
            _isRecording.value = false
            _isPaused.value = false
            _amplitude.value = 0f
            recordJob?.cancel()
            recordJob = null
            try { audioRecord?.stop() } catch (_: Throwable) {}
            try { audioRecord?.release() } catch (_: Throwable) {}
            audioRecord = null
            onError(e.message ?: "Failed to record audio")
        }
    }

    fun pauseRecording() {
        if (!_isRecording.value || _isPaused.value) return
        _isPaused.value = true
        recordJob?.cancel()
        recordJob = null
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Throwable) {}
        audioRecord = null
        releaseMicRoute()
        try { take?.flushToDisk(_peakSample.value, _markers.value) } catch (_: Throwable) {}
        _amplitude.value = 0f
        _isTooLoudWarning.value = false
    }

    @SuppressLint("MissingPermission")
    fun resumeRecording(onSuccess: () -> Unit = {}, onError: (String) -> Unit = {}) {
        if (!_isRecording.value || !_isPaused.value) return
        try {
            val syncedSettings = configuredSettings.copy(
                recordingAutoGainEnabled = autoGainEnabled,
                recordingInputGain = StudioPreferences.normalizeInputGain(micGainVolume),
                recordingSampleRateHz = activeHardwareSampleRateHz
            )
            val initialResolved = RecordingConfigValidator.resolve(syncedSettings)
            val opened = tryOpenAudioRecord(initialResolved)
            if (opened == null) {
                onError("Could not resume microphone recorder with device audio inputs.")
                return
            }
            val (recordInstance, effectiveResolved, _) = opened
            audioRecord = recordInstance
            _resolvedConfig.value = effectiveResolved
            audioRecord?.startRecording()
            val micNote = applySelectedMic(recordInstance)
            _isPaused.value = false
            if (micNote != null) speak(micNote)
            launchReadLoop(effectiveResolved, activeHardwareSampleRateHz)
            onSuccess()
        } catch (e: Exception) {
            _isPaused.value = true
            try { audioRecord?.stop() } catch (_: Throwable) {}
            try { audioRecord?.release() } catch (_: Throwable) {}
            audioRecord = null
            onError(e.message ?: "Failed to resume audio recording")
        }
    }

    fun discardRecording() {
        _isRecording.value = false
        _isPaused.value = false
        recordJob?.cancel()
        recordJob = null
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Throwable) {}
        audioRecord = null
        unregisterCallWatcher()
        releaseMicRoute()
        RecordingKeepAliveService.stop(context)
        takePausedByCall = false
        try { take?.abandon() } catch (_: Throwable) {}
        take = null
        takeBytesWritten = 0L
        takeOutgrewMemory = false
        _markers.value = emptyList()
        _peakSample.value = 0
        _amplitude.value = 0f
        _isTooLoudWarning.value = false
        _recordedDurationMs.value = 0L
        synchronized(streamLock) {
            recordedByteStream.reset()
        }
    }

    fun stopRecording(): ShortArray? {
        return stopRecordingWithDetails()?.studioPcm
    }

    fun stopRecordingWithDetails(): RecordedAudioResult? {
        if (!_isRecording.value) return null
        _isRecording.value = false
        _isPaused.value = false
        recordJob?.cancel()
        recordJob = null

        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null
        unregisterCallWatcher()
        releaseMicRoute()
        RecordingKeepAliveService.stop(context)
        takePausedByCall = false
        val outgrewMemory = takeOutgrewMemory
        val finishedTake = take
        take = null
        takeOutgrewMemory = false
        takeBytesWritten = 0L
        _amplitude.value = 0f
        _isTooLoudWarning.value = false

        if (outgrewMemory) {
            val savedFile = try { finishedTake?.finish() } catch (_: Throwable) { null }
            lastLongTakeFile = if (savedFile != null) {
                RecordingTakeStore.saveFinishedTakeToExports(context, savedFile, activeHardwareSampleRateHz, 1)
            } else {
                null
            }
            val name = lastLongTakeFile?.name
            if (name != null) {
                speak("The take was longer than the app can hold in memory. It is saved as $name in Music, Audio Studio. Open it with Open Audio to edit it.")
            } else {
                speak("The take was longer than the app can hold in memory, and it could not be saved. The sound is still on the phone in the recorder's own folder.")
            }
            return null
        }
        try { finishedTake?.abandon() } catch (_: Throwable) {}

        val bytes = synchronized(streamLock) {
            recordedByteStream.toByteArray()
        }
        if (bytes.isEmpty()) return null

        val shortCount = bytes.size / 2
        val shortBuffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val rawHardwarePcm = ShortArray(shortCount)
        shortBuffer.get(rawHardwarePcm)

        val studioPcm = if (activeHardwareSampleRateHz != StudioAudioProcessor.SAMPLE_RATE) {
            resampleLinear(rawHardwarePcm, activeHardwareSampleRateHz, StudioAudioProcessor.SAMPLE_RATE)
        } else {
            rawHardwarePcm
        }

        return RecordedAudioResult(
            studioPcm = studioPcm,
            rawHardwarePcm = rawHardwarePcm,
            hardwareSampleRateHz = activeHardwareSampleRateHz,
            channelCount = activeChannelCount,
            resolvedConfig = _resolvedConfig.value
        )
    }

    /** The highest point the take has reached, in dBFS. Kept, so speech can read it at any time. */
    fun peakDbfs(): Double {
        val peak = _peakSample.value.coerceAtLeast(1)
        return 20.0 * kotlin.math.log10(peak / 32767.0)
    }

    fun setPeakCeiling(dbfs: Float) {
        peakCeilingDbfs = dbfs.coerceIn(-40f, 0f)
        try { StudioPreferences.saveRecordingPeakCeilingDbfs(context, peakCeilingDbfs) } catch (_: Throwable) {}
    }

    /** Drops a marker into the take where it has reached, and hands back the place it landed. */
    fun markMoment(): Long? {
        if (!_isRecording.value) return null
        val position = _recordedDurationMs.value
        _markers.value = _markers.value + position
        return position
    }

    /** Hands over the markers made during the take, and clears them for the next one. */
    fun consumeMarkers(): List<Long> {
        val marks = _markers.value
        _markers.value = emptyList()
        return marks
    }

    fun estimateCapacity(): RecordingCapacity {
        val resolved = _resolvedConfig.value
        return RecordingTakeStore.estimateCapacity(context, resolved.sampleRateHz, resolved.channelCount)
    }

    fun micOptions(): List<RecordingMicOption> {
        val devices = inputDevices()
        val builtIn = devices.isEmpty() || devices.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
        val wired = devices.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        val bluetooth = devices.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
        return listOf(
            RecordingMicOption(RecordingTakeStore.MIC_BUILTIN, "Phone microphone", builtIn),
            RecordingMicOption(RecordingTakeStore.MIC_WIRED, "Wired headset microphone", wired),
            RecordingMicOption(RecordingTakeStore.MIC_BLUETOOTH, "Bluetooth headset microphone", bluetooth)
        )
    }

    fun selectMic(key: String) {
        selectedMicKey = when (key) {
            RecordingTakeStore.MIC_WIRED, RecordingTakeStore.MIC_BLUETOOTH -> key
            else -> RecordingTakeStore.MIC_BUILTIN
        }
        try { StudioPreferences.saveRecordingMicDevice(context, selectedMicKey) } catch (_: Throwable) {}
    }

    fun selectedMicLabel(): String = when (selectedMicKey) {
        RecordingTakeStore.MIC_WIRED -> "Wired headset microphone"
        RecordingTakeStore.MIC_BLUETOOTH -> "Bluetooth headset microphone"
        else -> "Phone microphone"
    }

    private fun inputDevices(): List<AudioDeviceInfo> {
        return try {
            val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            manager?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.toList() ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /** Points the recorder at the microphone he chose. Hands back a line to speak when it fell back. */
    private fun applySelectedMic(record: AudioRecord): String? {
        val key = selectedMicKey
        if (key == RecordingTakeStore.MIC_BUILTIN) return null
        val wanted = when (key) {
            RecordingTakeStore.MIC_WIRED -> intArrayOf(
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE
            )
            else -> intArrayOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
        }
        val label = if (key == RecordingTakeStore.MIC_BLUETOOTH) {
            "Bluetooth headset microphone"
        } else {
            "Wired headset microphone"
        }
        val device = inputDevices().firstOrNull { info -> wanted.any { it == info.type } }
            ?: return "The $label is not connected, so this take is using the phone microphone."
        val pointed = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) record.setPreferredDevice(device) else true
        } catch (_: Throwable) {
            false
        }
        if (!pointed) return "The $label could not be selected, so this take is using the phone microphone."
        if (key == RecordingTakeStore.MIC_BLUETOOTH && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val opened = try {
                val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                manager?.setCommunicationDevice(device) ?: false
            } catch (_: Throwable) {
                false
            }
            if (!opened) {
                return "The Bluetooth headset could not be opened, so this take is using the phone microphone."
            }
            bluetoothRouteInUse = true
        }
        return null
    }

    private fun releaseMicRoute() {
        if (!bluetoothRouteInUse) return
        bluetoothRouteInUse = false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        try {
            val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            manager?.clearCommunicationDevice()
        } catch (_: Throwable) {
        }
    }

    private fun startTakeMirror(resolved: ResolvedRecordingConfig) {
        try { take?.abandon() } catch (_: Throwable) {}
        take = RecordingTakeStore.startTake(context, resolved.sampleRateHz, 1)
        try { take?.flushToDisk(_peakSample.value, _markers.value) } catch (_: Throwable) {}
    }

    /** Watches for the phone silencing the microphone, which is what a call coming in looks like. */
    private fun registerCallWatcher() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (audioRecordingCallback != null) return
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val callback = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
                val silenced = try { configs.any { it.isClientSilenced } } catch (_: Throwable) { false }
                onMicrophoneSilenced(silenced)
            }
        }
        try {
            manager.registerAudioRecordingCallback(callback, android.os.Handler(android.os.Looper.getMainLooper()))
            audioRecordingCallback = callback
        } catch (_: Throwable) {
            audioRecordingCallback = null
        }
    }

    private fun unregisterCallWatcher() {
        val callback = audioRecordingCallback ?: return
        audioRecordingCallback = null
        try {
            val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            manager?.unregisterAudioRecordingCallback(callback)
        } catch (_: Throwable) {
        }
    }

    private fun onMicrophoneSilenced(silenced: Boolean) {
        if (!_isRecording.value) return
        if (silenced) {
            if (_isPaused.value) return
            takePausedByCall = true
            val where = spokenDuration(_recordedDurationMs.value)
            pauseRecording()
            speak("A call came in, so the recording paused at $where. It carries on when the call ends.")
        } else if (takePausedByCall) {
            takePausedByCall = false
            val where = spokenDuration(_recordedDurationMs.value)
            resumeRecording(
                onSuccess = { speak("The call ended. Recording carried on from $where.") },
                onError = { problem ->
                    speak("The call ended, but recording could not restart: $problem. The take is kept up to $where.")
                }
            )
        }
    }

    /** Speaks a line to the user straight away, from whichever screen is open. */
    private fun speak(message: String) {
        try {
            com.example.accessibility.AccessibilityHelper.announceForAccessibility(context, message)
        } catch (_: Throwable) {
        }
    }

    private fun spokenDbfs(value: Double): String {
        val rounded = kotlin.math.round(value).toInt()
        return if (rounded < 0) "minus ${-rounded} dB" else "$rounded dB"
    }

    /**
     * False once a long take has filled the heap, so the sound keeps going to the phone instead of
     * dying. A short take always stays in memory, even in a project that is already using a lot of
     * it, so the take still lands in the project the way it always has.
     */
    private fun hasMemoryRoomForMore(): Boolean {
        return try {
            val runtime = Runtime.getRuntime()
            val free = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())
            val held = synchronized(streamLock) { recordedByteStream.size().toLong() }
            free > MEMORY_FLOOR_BYTES || held < SMALL_TAKE_BYTES
        } catch (_: Throwable) {
            true
        }
    }

    private fun spokenDuration(millis: Long): String {
        val totalSeconds = millis.coerceAtLeast(0L) / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return when {
            minutes <= 0L -> "$seconds second${if (seconds == 1L) "" else "s"}"
            seconds == 0L -> "$minutes minute${if (minutes == 1L) "" else "s"}"
            else -> "$minutes minute${if (minutes == 1L) "" else "s"} $seconds second${if (seconds == 1L) "" else "s"}"
        }
    }

    internal fun seedRecordingStateForTest(
        samples: ShortArray,
        sampleRateHz: Int = StudioAudioProcessor.SAMPLE_RATE,
        isRecordingState: Boolean = true,
        isPausedState: Boolean = false
    ) {
        activeHardwareSampleRateHz = sampleRateHz.coerceAtLeast(8000)
        sampleRate = activeHardwareSampleRateHz
        val outBytes = ByteArray(samples.size * 2)
        ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(samples)
        synchronized(streamLock) {
            recordedByteStream.reset()
            recordedByteStream.write(outBytes, 0, outBytes.size)
        }
        _isRecording.value = isRecordingState
        _isPaused.value = isPausedState
        _recordedDurationMs.value = (samples.size * 1000L) / activeHardwareSampleRateHz
    }

    companion object {
        /** Kept free so the app can still finish the take and write its file when the heap is full. */
        private const val MEMORY_FLOOR_BYTES = 64L * 1024L * 1024L

        /** About six minutes at 44.1 kHz. Below this the take always stays in memory. */
        private const val SMALL_TAKE_BYTES = 32L * 1024L * 1024L

        fun resampleLinear(input: ShortArray, fromRate: Int, toRate: Int): ShortArray {
            if (input.isEmpty() || fromRate <= 0 || toRate <= 0 || fromRate == toRate) return input
            val targetLen = ((input.size.toDouble() * toRate.toDouble()) / fromRate.toDouble())
                .toInt()
                .coerceAtLeast(1)
            val output = ShortArray(targetLen)
            val ratio = (input.size - 1).toDouble() / (targetLen - 1).coerceAtLeast(1).toDouble()
            for (i in 0 until targetLen) {
                val pos = i * ratio
                val idx0 = pos.toInt().coerceIn(0, input.lastIndex)
                val idx1 = (idx0 + 1).coerceAtMost(input.lastIndex)
                val frac = (pos - idx0).toFloat()
                val interpolated = input[idx0] * (1f - frac) + input[idx1] * frac
                output[i] = interpolated.toInt().coerceIn(-32767, 32767).toShort()
            }
            return output
        }
    }
}
