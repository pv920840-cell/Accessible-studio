package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object AudioEffectsProEngine {

    enum class VoiceOverPreset(
        val displayName: String,
        val subtitle: String,
        val voiceGain: Float,
        val musicVolume: Float,
        val duckFactor: Float,
        val autoDuckEnabled: Boolean
    ) {
        TUTORIAL(
            displayName = "Tutorial & Podcast",
            subtitle = "Crisp narration over gentle auto-ducked background bed",
            voiceGain = 1.1f,
            musicVolume = 0.45f,
            duckFactor = 0.25f,
            autoDuckEnabled = true
        ),
        STORYTELLING(
            displayName = "Storytelling & Audiobook",
            subtitle = "Deep warm speech with ultra-quiet music underneath",
            voiceGain = 1.15f,
            musicVolume = 0.35f,
            duckFactor = 0.18f,
            autoDuckEnabled = true
        ),
        ENERGETIC_AD(
            displayName = "Promo / YouTube Intro",
            subtitle = "Punchy foreground voice and energetic music swell",
            voiceGain = 1.2f,
            musicVolume = 0.65f,
            duckFactor = 0.35f,
            autoDuckEnabled = true
        ),
        BALANCED_DUET(
            displayName = "Balanced Steady Blend",
            subtitle = "Even mix without heavy dynamic ducking",
            voiceGain = 1.0f,
            musicVolume = 0.50f,
            duckFactor = 0.70f,
            autoDuckEnabled = false
        )
    }

    enum class VolumeShapeType(val label: String) {
        BELL_BOOST("Bell Boost"),
        DUCK_VALLEY("Duck Valley"),
        FADE_IN("Fade In"),
        FADE_OUT("Fade Out"),
        BOOST_PEAK("Boost Peak")
    }

    fun invertPhase(
        samples: ShortArray,
        startMs: Long = 0L,
        endMs: Long = Long.MAX_VALUE,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceAtLeast(8000)
        val out = samples.copyOf()
        val sIdx = ((startMs.coerceAtLeast(0L).toDouble() / 1000.0) * sr).toInt().coerceIn(0, out.size)
        val eIdx = if (endMs == Long.MAX_VALUE) out.size else ((endMs.coerceAtLeast(0L).toDouble() / 1000.0) * sr).toInt().coerceIn(sIdx, out.size)
        for (i in sIdx until eIdx) {
            out[i] = (-out[i].toInt()).coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    fun applyChannelMixer(
        samples: ShortArray,
        leftGain: Float = 1.0f,
        rightGain: Float = 1.0f
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val avgGain = ((leftGain + rightGain) * 0.5f).coerceIn(0f, 3.0f)
        return ShortArray(samples.size) { i ->
            (samples[i] * avgGain).roundToInt().coerceIn(-32767, 32767).toShort()
        }
    }

    fun applyMultichannelMix(
        main: ShortArray,
        overlay: ShortArray?,
        startMs: Long = 0L
    ): ShortArray {
        if (main.isEmpty()) return overlay?.copyOf() ?: main
        if (overlay == null || overlay.isEmpty()) return main.copyOf()
        return StudioAudioProcessor.mixAudioTracks(
            main = main,
            overlay = overlay,
            startMs = startMs,
            mainVolume = 0.85f,
            overlayVolume = 0.85f,
            applyPeakLimiter = true
        )
    }

    fun applyLoudnessContour(
        samples: ShortArray,
        boostDb: Float = 5.0f,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val safeBoost = boostDb.coerceIn(-12f, 14f)
        return StudioAudioProcessor.apply7BandEqualizer(
            input = samples,
            db60 = safeBoost * 0.85f,
            db150 = safeBoost * 0.45f,
            db400 = -safeBoost * 0.10f,
            db1k = 0f,
            db2k5 = safeBoost * 0.25f,
            db6k = safeBoost * 0.65f,
            db15k = safeBoost * 0.80f,
            sampleRate = sampleRate
        )
    }

    fun applyPanAndStereoCenter(
        samples: ShortArray,
        panValue: Float = 0.0f,
        centerWidth: Float = 0.5f,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val panGain = 1.0f - (abs(panValue.coerceIn(-1f, 1f)) * 0.22f)
        val widthBoost = (1.0f + (centerWidth.coerceIn(0f, 1f) - 0.5f) * 0.18f)
        val out = ShortArray(samples.size)
        var prev = 0f
        val delaySamples = (sampleRate * 0.012).toInt().coerceIn(8, 1200)
        val comb = FloatArray(delaySamples)
        var pos = 0
        for (i in samples.indices) {
            val s = samples[i].toFloat()
            val delayed = comb[pos]
            comb[pos] = s
            pos = (pos + 1) % delaySamples
            val sideEmph = (s - delayed) * (centerWidth.coerceIn(0f, 1f) * 0.18f)
            val blended = (s * panGain * widthBoost + sideEmph)
            prev = blended
            out[i] = prev.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun softLimitToShort(x: Float): Short {
        val ax = abs(x)
        val knee = 28000f
        val ceiling = 32700f
        val out = if (ax <= knee) {
            x
        } else {
            val head = ceiling - knee
            val shaped = knee + head * kotlin.math.tanh(((ax - knee) / head).toDouble()).toFloat()
            if (x >= 0f) shaped else -shaped
        }
        return out.roundToInt().coerceIn(-32767, 32767).toShort()
    }

    private class SpeechFrameCacheEntry(
        val samplesRef: java.lang.ref.WeakReference<ShortArray>,
        val sampleCount: Int,
        val startOffset: Int,
        val sampleRate: Int,
        val frameSamples: Int,
        val fingerprint: Long,
        val frames: BooleanArray
    )

    private val speechFrameCacheLock = Any()
    private val speechFrameCache = ArrayList<SpeechFrameCacheEntry>(6)

    private fun computeQuickFingerprint(
        samples: ShortArray,
        startOffset: Int = 0,
        sampleCount: Int = (samples.size - startOffset).coerceAtLeast(0)
    ): Long {
        if (sampleCount <= 0 || startOffset < 0 || startOffset >= samples.size) return 0L
        val len = min(sampleCount, samples.size - startOffset)
        var h = len.toLong() * 31L + samples[startOffset].toLong()
        val probes = 24
        val step = (len / probes).coerceAtLeast(1)
        var i = 0
        var count = 0
        while (i < len && count < probes) {
            h = h * 1315423911L xor samples[startOffset + i].toLong()
            i += step
            count++
        }
        h = h * 31L + samples[startOffset + len - 1].toLong()
        return h
    }

    /**
     * Public fast speech-frame detector cached by WeakReference + fingerprint so repeated
     * Voiceover previews start instantaneously without pinning large PCM arrays in heap.
     */
    internal fun computeSpeechFramesForPreview(
        voiceTrack: ShortArray,
        sampleRate: Int,
        frameSamples: Int
    ): BooleanArray {
        return computeAdaptiveSpeechFrames(voiceTrack, sampleRate, frameSamples)
    }

    /**
     * Computes a 10ms-frame speech-activity mask with adaptive threshold, 40ms pre-attack lookahead,
     * and 220ms hangover so background music dips smoothly right as speech begins, holds steadily
     * across short inter-syllable gaps, and smoothly swells back up during real pauses or after speech ends.
     */
    private fun computeAdaptiveSpeechFrames(
        voiceTrack: ShortArray,
        sampleRate: Int,
        frameSamples: Int,
        startOffset: Int = 0,
        sampleCount: Int = (voiceTrack.size - startOffset).coerceAtLeast(0)
    ): BooleanArray {
        val safeStart = startOffset.coerceIn(0, voiceTrack.size)
        val safeCount = min(sampleCount, voiceTrack.size - safeStart).coerceAtLeast(0)
        if (safeCount <= 0 || frameSamples <= 0) return BooleanArray(0)
        val safeSr = sampleRate.coerceIn(8000, 192000)
        val fp = computeQuickFingerprint(voiceTrack, safeStart, safeCount)
        synchronized(speechFrameCacheLock) {
            speechFrameCache.removeAll { it.samplesRef.get() == null }
            for (idx in speechFrameCache.indices) {
                val entry = speechFrameCache[idx]
                val cachedArr = entry.samplesRef.get()
                if (cachedArr != null &&
                    entry.sampleRate == safeSr &&
                    entry.frameSamples == frameSamples &&
                    entry.sampleCount == safeCount &&
                    ((cachedArr === voiceTrack && entry.startOffset == safeStart) || entry.fingerprint == fp)
                ) {
                    if (idx > 0) {
                        speechFrameCache.removeAt(idx)
                        speechFrameCache.add(0, entry)
                    }
                    return entry.frames
                }
            }
        }

        val totalFrames = (safeCount + frameSamples - 1) / frameSamples
        val frameRms = FloatArray(totalFrames)
        val framePeak = FloatArray(totalFrames)
        val nonZeroRms = FloatArray(totalFrames)
        var nonZeroCount = 0
        var maxPeak = 0f
        val stride = if (frameSamples > 640) 2 else 1
        val endLimit = safeStart + safeCount

        for (f in 0 until totalFrames) {
            val start = safeStart + f * frameSamples
            val end = min(start + frameSamples, endLimit)
            var count = 0
            var sumSq = 0.0
            var peak = 0f
            var i = start
            while (i < end) {
                val v = abs(voiceTrack[i].toFloat())
                sumSq += v * v
                if (v > peak) peak = v
                count++
                i += stride
            }
            val rms = if (count > 0) sqrt(sumSq / count).toFloat() else 0f
            frameRms[f] = rms
            framePeak[f] = peak
            if (peak > maxPeak) maxPeak = peak
            if (rms > 1f) {
                nonZeroRms[nonZeroCount++] = rms
            }
        }

        if (nonZeroCount == 0) return BooleanArray(totalFrames)
        java.util.Arrays.sort(nonZeroRms, 0, nonZeroCount)
        val lastIdx = nonZeroCount - 1
        val p15 = nonZeroRms[(nonZeroCount * 0.15f).toInt().coerceIn(0, lastIdx)]
        val p90 = nonZeroRms[(nonZeroCount * 0.90f).toInt().coerceIn(0, lastIdx)]

        // Below ~-47 dBFS RMS and -42 dBFS peak is treated as silence / room tone only
        if (p90 < 140f && maxPeak < 280f) {
            return BooleanArray(totalFrames)
        }

        val baseAdaptiveThresh = max(140f, min(p90 * 0.22f, 650f))
        val rmsThresh = if (p15 > 80f && p90 > p15 * 2.2f) {
            val noiseAware = p15 * 1.85f + (p90 - p15) * 0.14f
            max(baseAdaptiveThresh, min(noiseAware, p90 * 0.45f)).coerceAtLeast(140f)
        } else {
            baseAdaptiveThresh
        }
        val peakThresh = max(280f, rmsThresh * 1.8f)

        val rawActive = BooleanArray(totalFrames)
        for (f in 0 until totalFrames) {
            rawActive[f] = frameRms[f] >= rmsThresh || framePeak[f] >= peakThresh
        }

        // Lookahead (~40ms) + Hangover (~220ms) for smooth pre-ducking and pause-friendly release
        val lookaheadFrames = ((0.040 * safeSr) / frameSamples).roundToInt().coerceIn(1, 8)
        val hangoverFrames = ((0.220 * safeSr) / frameSamples).roundToInt().coerceIn(4, 40)

        val withLookahead = BooleanArray(totalFrames)
        for (f in 0 until totalFrames) {
            var active = rawActive[f]
            if (!active) {
                val endLook = min(totalFrames - 1, f + lookaheadFrames)
                for (k in (f + 1)..endLook) {
                    if (rawActive[k]) {
                        active = true
                        break
                    }
                }
            }
            withLookahead[f] = active
        }

        val smoothed = BooleanArray(totalFrames)
        var hold = 0
        for (f in 0 until totalFrames) {
            if (withLookahead[f]) {
                hold = hangoverFrames
                smoothed[f] = true
            } else if (hold > 0) {
                hold--
                smoothed[f] = true
            }
        }
        synchronized(speechFrameCacheLock) {
            speechFrameCache.removeAll { it.samplesRef.get() == null }
            if (speechFrameCache.size >= 6) {
                speechFrameCache.removeAt(speechFrameCache.lastIndex)
            }
            speechFrameCache.add(
                0,
                SpeechFrameCacheEntry(
                    samplesRef = java.lang.ref.WeakReference(voiceTrack),
                    sampleCount = safeCount,
                    startOffset = safeStart,
                    sampleRate = safeSr,
                    frameSamples = frameSamples,
                    fingerprint = fp,
                    frames = smoothed
                )
            )
        }
        return smoothed
    }

    fun applyVoiceOverDuck(
        mainTrack: ShortArray,
        voiceClip: ShortArray,
        insertAtMs: Long = 0L,
        musicDuckFactor: Float = 0.25f,
        voiceGain: Float = 1.0f,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (mainTrack.isEmpty()) return voiceClip.copyOf()
        if (voiceClip.isEmpty()) return mainTrack.copyOf()

        val sr = sampleRate.coerceAtLeast(8000)
        val signedSampleOffset = ((insertAtMs.toDouble() / 1000.0) * sr).roundToInt()
        val mainStartIndex = signedSampleOffset.coerceAtLeast(0)
        val clipSkip = (-signedSampleOffset).coerceAtLeast(0)
        val usableClipLen = (voiceClip.size - clipSkip).coerceAtLeast(0)
        val totalLen = max(mainTrack.size, mainStartIndex + usableClipLen)
        val out = ShortArray(totalLen)

        val taperSamples = ((0.005 * sr).toInt()).coerceIn(1, 220)
        val duck = musicDuckFactor.coerceIn(0.05f, 1.0f)
        val vGain = voiceGain.coerceIn(0f, 3.0f)

        val frameSamples = ((0.010 * sr).roundToInt()).coerceAtLeast(16)
        val speechFrames = computeAdaptiveSpeechFrames(
            voiceTrack = voiceClip,
            sampleRate = sr,
            frameSamples = frameSamples,
            startOffset = clipSkip,
            sampleCount = usableClipLen
        )
        val lookaheadSamples = ((0.035 * sr).roundToInt()).coerceAtLeast(1)

        val attackAlpha = (1.0 - exp(-1.0 / (0.055 * sr))).toFloat()
        val releaseAlpha = (1.0 - exp(-1.0 / (0.320 * sr))).toFloat()
        var bgFactor = 1.0f

        for (i in 0 until totalLen) {
            val bg = if (i < mainTrack.size) mainTrack[i].toFloat() else 0f

            val probeRel = (i - mainStartIndex) + lookaheadSamples
            val frameIdx = if (probeRel >= 0) probeRel / frameSamples else -1
            val speechAhead = frameIdx in speechFrames.indices && speechFrames[frameIdx]
            val targetDuck = if (speechAhead) duck else 1.0f
            val alpha = if (targetDuck < bgFactor) attackAlpha else releaseAlpha
            bgFactor += (targetDuck - bgFactor) * alpha

            var fg = 0f
            val clipIdx = (i - mainStartIndex) + clipSkip
            if (i >= mainStartIndex && clipIdx in voiceClip.indices) {
                val rel = i - mainStartIndex
                val taper = when {
                    clipSkip > 0 && rel < taperSamples -> rel.toFloat() / taperSamples.toFloat()
                    rel >= usableClipLen - taperSamples -> ((usableClipLen - rel).coerceAtLeast(0)).toFloat() / taperSamples.toFloat()
                    else -> 1.0f
                }
                fg = voiceClip[clipIdx] * vGain * taper
            }

            out[i] = softLimitToShort(bg * bgFactor + fg)
        }
        return out
    }

    fun applySmartMusicBedAutoDuck(
        voiceTrack: ShortArray,
        musicPcm: ShortArray,
        duckLevel: Float = 0.25f,
        voiceGain: Float = 1.0f,
        musicBaseVolume: Float = 0.55f,
        autoDuckEnabled: Boolean = true,
        loopMusic: Boolean = true,
        fadeOutTailMs: Long = 500L,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE,
        startOffsetMs: Long = 0L
    ): ShortArray {
        if (voiceTrack.isEmpty()) return ShortArray(0)
        if (musicPcm.isEmpty()) {
            return ShortArray(voiceTrack.size) { i ->
                softLimitToShort(voiceTrack[i] * voiceGain)
            }
        }

        val sr = sampleRate.coerceIn(8000, 192000)
        val totalLen = voiceTrack.size
        val signedOffsetSamples = ((startOffsetMs.toDouble() / 1000.0) * sr).roundToInt()
        val tailSamples = ((fadeOutTailMs.coerceAtLeast(0L).toDouble() / 1000.0) * sr).roundToInt()
        val duck = (if (duckLevel.isFinite()) duckLevel else 0.25f).coerceIn(0.05f, 1.0f)
        val vGain = (if (voiceGain.isFinite()) voiceGain else 1.0f).coerceIn(0f, 3.0f)
        val mBase = (if (musicBaseVolume.isFinite()) musicBaseVolume else 0.55f).coerceIn(0f, 2.0f)

        val frameSamples = ((0.010 * sr).roundToInt()).coerceAtLeast(16)
        val speechFrames = if (autoDuckEnabled) {
            computeAdaptiveSpeechFrames(voiceTrack, sr, frameSamples)
        } else {
            BooleanArray(0)
        }

        // Smooth sample-rate-independent attack (~55ms) and release (~320ms) gain envelope
        val attackAlpha = (1.0 - exp(-1.0 / (0.055 * sr))).toFloat()
        val releaseAlpha = (1.0 - exp(-1.0 / (0.320 * sr))).toFloat()
        val loopFadeSamples = ((0.012 * sr).roundToInt()).coerceIn(1, (musicPcm.size / 4).coerceAtLeast(1))
        var duckGain = 1.0f
        val out = ShortArray(totalLen)

        for (i in 0 until totalLen) {
            val vRaw = voiceTrack[i].toFloat()
            val frameIdx = i / frameSamples
            val isSpeechActive = autoDuckEnabled && frameIdx in speechFrames.indices && speechFrames[frameIdx]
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

            out[i] = softLimitToShort(vRaw * vGain + musicSample * mBase * duckGain * tailFactor)
        }
        return out
    }

    fun applyShapeVolume(
        samples: ShortArray,
        startMs: Long,
        endMs: Long,
        shape: VolumeShapeType,
        depth: Float = 0.5f,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceAtLeast(8000)
        val sIdx = ((startMs.coerceAtLeast(0L).toDouble() / 1000.0) * sr).toInt().coerceIn(0, samples.size)
        val eIdx = ((endMs.coerceAtLeast(0L).toDouble() / 1000.0) * sr).toInt().coerceIn(sIdx, samples.size)
        if (eIdx <= sIdx) return samples.copyOf()

        val out = samples.copyOf()
        val span = (eIdx - sIdx).coerceAtLeast(1)
        val d = depth.coerceIn(0.05f, 0.95f)
        for (i in sIdx until eIdx) {
            val t = (i - sIdx).toFloat() / span.toFloat()
            val gain = when (shape) {
                VolumeShapeType.DUCK_VALLEY -> 1.0f - d * sin(PI * t).toFloat()
                VolumeShapeType.FADE_IN -> (1.0f - d) + d * t
                VolumeShapeType.FADE_OUT -> 1.0f - d * t
                VolumeShapeType.BELL_BOOST, VolumeShapeType.BOOST_PEAK -> 1.0f + d * sin(PI * t).toFloat()
            }
            out[i] = (out[i] * gain).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    fun applySingleBandParametricEq(
        samples: ShortArray,
        centerHz: Float = 1000f,
        q: Float = 1.4f,
        gainDb: Float = 0f,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty() || abs(gainDb) < 0.05f) return samples.copyOf()
        val sr = sampleRate.coerceAtLeast(8000).toDouble()
        val freq = centerHz.coerceIn(40f, (sr * 0.45).toFloat()).toDouble()
        val safeQ = q.coerceIn(0.3f, 8.0f).toDouble()
        val aGain = 10.0.pow(gainDb.coerceIn(-18f, 18f) / 40.0)
        val w0 = 2.0 * PI * freq / sr
        val alpha = sin(w0) / (2.0 * safeQ)
        val cosW0 = cos(w0)

        val b0 = 1.0 + alpha * aGain
        val b1 = -2.0 * cosW0
        val b2 = 1.0 - alpha * aGain
        val a0 = 1.0 + alpha / aGain
        val a1 = -2.0 * cosW0
        val a2 = 1.0 - alpha / aGain

        val nb0 = b0 / a0
        val nb1 = b1 / a0
        val nb2 = b2 / a0
        val na1 = a1 / a0
        val na2 = a2 / a0

        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0
        val out = ShortArray(samples.size)
        for (i in samples.indices) {
            val x0 = samples[i].toDouble()
            val y0 = nb0 * x0 + nb1 * x1 + nb2 * x2 - na1 * y1 - na2 * y2
            x2 = x1
            x1 = x0
            y2 = y1
            y1 = y0
            out[i] = y0.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /**
     * Genuine physical Doppler flyby processor:
     * Produces a smooth, duration-independent approach-pass-recede pitch curve
     * with 4-point cubic Hermite interpolation, distance-based proximity gain,
     * and gentle air-absorption low-pass filtering at the far ends without clipping.
     */
    fun applyDopplerMotion(
        samples: ShortArray,
        dopplerIntensity: Float = 0.70f,
        proximityDepth: Float = 0.75f,
        passes: Int = 1,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (samples.size < 4) return samples
        @Suppress("UNUSED_VARIABLE")
        val sr = sampleRate.coerceAtLeast(8000)
        val depth = dopplerIntensity.coerceIn(0f, 1f)
        val prox = proximityDepth.coerceIn(0f, 1f)
        val passCount = passes.coerceIn(1, 4)
        if (depth <= 0.005f && prox <= 0.005f) return samples.clone()

        val len = samples.size
        val denom = (len - 1).coerceAtLeast(1).toDouble()
        // Instantaneous rate r(u) = 1 + delta * cos(PI * passCount * u), max pitch delta up to +/-42%
        val delta = (depth * 0.42).coerceIn(0.0, 0.45)
        val phaseFreq = PI * passCount.toDouble()
        val out = ShortArray(len)
        var lpState = samples[0].toDouble()

        fun cubicSample(pos: Double): Double {
            val idx1 = pos.toInt().coerceIn(0, len - 1)
            val idx0 = (idx1 - 1).coerceAtLeast(0)
            val idx2 = (idx1 + 1).coerceAtMost(len - 1)
            val idx3 = (idx1 + 2).coerceAtMost(len - 1)
            val t = (pos - idx1).coerceIn(0.0, 1.0)
            val y0 = samples[idx0].toDouble()
            val y1 = samples[idx1].toDouble()
            val y2 = samples[idx2].toDouble()
            val y3 = samples[idx3].toDouble()
            val c0 = y1
            val c1 = 0.5 * (y2 - y0)
            val c2 = y0 - 2.5 * y1 + 2.0 * y2 - 0.5 * y3
            val c3 = 0.5 * (y3 - y0) + 1.5 * (y1 - y2)
            return ((c3 * t + c2) * t + c1) * t + c0
        }

        for (i in 0 until len) {
            val u = i.toDouble() / denom
            // Integral of r(u): R(0)=0, R(1)=1, strictly monotonic pitch rise-to-drop sweep
            val warps = (delta / phaseFreq) * sin(phaseFreq * u)
            val mappedU = (u + warps).coerceIn(0.0, 1.0)
            val rawSample = cubicSample(mappedU * denom)

            // Closest-pass proximity peaks near mid-sweep for each pass
            val passWave = kotlin.math.abs(sin(phaseFreq * u))
            val proximityFactor = passWave
            // Air absorption warms far audio subtly without losing clarity at closest pass
            val lpAlpha = (0.28 + 0.72 * proximityFactor).coerceIn(0.25, 1.0)
            lpState += lpAlpha * (rawSample - lpState)
            val airFiltered = rawSample * (1.0 - prox * 0.35 * (1.0 - proximityFactor)) +
                lpState * (prox * 0.35 * (1.0 - proximityFactor))

            // Smooth distance loudness contour bounded to avoid clipping
            val ampSweep = 1.0 - (prox * 0.52) + (prox * 0.62 * proximityFactor)
            val shaped = airFiltered * ampSweep
            val normalized = if (kotlin.math.abs(shaped) > 31500.0) {
                kotlin.math.sign(shaped) * (31500.0 + (kotlin.math.abs(shaped) - 31500.0) * 0.25)
            } else shaped
            out[i] = normalized.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    fun applyDopplerAndBias(
        samples: ShortArray,
        dopplerIntensity: Float = 0.70f,
        dcBiasOffset: Float = 0f,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val dopplered = applyDopplerMotion(samples, dopplerIntensity, proximityDepth = 0.75f, passes = 1, sampleRate = sampleRate)
        val biasSamples = (dcBiasOffset.coerceIn(-0.2f, 0.2f) * 32767f)
        if (kotlin.math.abs(biasSamples) < 1f) return dopplered
        val out = ShortArray(dopplered.size)
        for (i in dopplered.indices) {
            out[i] = (dopplered[i] + biasSamples).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    fun applyFilterSweep(
        samples: ShortArray,
        isBandStop: Boolean,
        bandCenterHz: Float,
        hpCutoffHz: Float,
        lpCutoffHz: Float,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceAtLeast(8000)
        var cur = StudioAudioProcessor.applyHighPassFilter(samples, hpCutoffHz.coerceIn(20f, 4000f), sr)
        cur = StudioAudioProcessor.applyLowPassFilter(cur, lpCutoffHz.coerceIn(400f, 18000f), sr)
        cur = if (isBandStop) {
            StudioAudioProcessor.applyNotchFilter(cur, bandCenterHz.coerceIn(40f, 12000f), (bandCenterHz * 0.35f).coerceIn(40f, 1200f), sr)
        } else {
            StudioAudioProcessor.applyBandPassFilter(cur, bandCenterHz.coerceIn(80f, 10000f), (lpCutoffHz - hpCutoffHz).coerceIn(400f, 8000f), sr)
        }
        return cur
    }

    fun applyCensorEffect(
        samples: ShortArray,
        mode: String,
        bleepHz: Float = 1000f,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceAtLeast(8000)
        return when (mode) {
            "SILENCE" -> ShortArray(samples.size)
            "REVERSE_SCRAMBLE" -> StudioAudioProcessor.reverseAudio(samples)
            "WHITE_NOISE" -> {
                var seed = 0x5EED1234L
                ShortArray(samples.size) {
                    seed = (seed * 1664525L + 1013904223L) and 0xFFFFFFFFL
                    val rnd = ((seed.toFloat() / 0xFFFFFFFFL.toFloat()) * 2f - 1f)
                    (rnd * 6500f).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            }
            else -> {
                val freq = bleepHz.coerceIn(200f, 4000f).toDouble()
                val fadeSamples = (sr * 0.010).toInt().coerceIn(1, samples.size / 4 + 1)
                ShortArray(samples.size) { i ->
                    val env = when {
                        i < fadeSamples -> i.toFloat() / fadeSamples
                        i >= samples.size - fadeSamples -> (samples.size - i).coerceAtLeast(0).toFloat() / fadeSamples
                        else -> 1f
                    }
                    (sin(2.0 * PI * freq * i / sr) * 14000.0 * env).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            }
        }
    }
}
