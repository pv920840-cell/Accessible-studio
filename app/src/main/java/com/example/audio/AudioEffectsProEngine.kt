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
        val releaseSamples = ((0.18 * sr).toInt()).coerceAtLeast(16)
        val voiceActiveEnd = mainStartIndex + usableClipLen

        for (i in 0 until totalLen) {
            val bg = if (i < mainTrack.size) mainTrack[i].toFloat() else 0f
            val bgFactor = when {
                i < mainStartIndex -> 1.0f
                i < voiceActiveEnd -> duck
                i < voiceActiveEnd + releaseSamples -> {
                    val t = (i - voiceActiveEnd).toFloat() / releaseSamples.toFloat()
                    duck + (1.0f - duck) * t
                }
                else -> 1.0f
            }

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

            var sum = bg * bgFactor + fg
            if (abs(sum) > 31500f) {
                sum = atan(sum / 31500f) * 31500f
            }
            out[i] = sum.roundToInt().coerceIn(-32767, 32767).toShort()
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
                (voiceTrack[i] * voiceGain).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        val sr = sampleRate.coerceAtLeast(8000)
        val totalLen = voiceTrack.size
        val signedOffsetSamples = ((startOffsetMs.toDouble() / 1000.0) * sr).roundToInt()
        val tailSamples = ((fadeOutTailMs.coerceAtLeast(0L).toDouble() / 1000.0) * sr).roundToInt()
        val duck = duckLevel.coerceIn(0.05f, 1.0f)
        val vGain = voiceGain.coerceIn(0f, 3.0f)
        val mBase = musicBaseVolume.coerceIn(0f, 2.0f)

        var voiceEnv = 0f
        var duckGain = 1.0f
        val speechThresh = 700f
        val out = ShortArray(totalLen)

        for (i in 0 until totalLen) {
            val vRaw = voiceTrack[i].toFloat()
            val vAbs = abs(vRaw)
            voiceEnv = if (vAbs > voiceEnv) voiceEnv * 0.85f + vAbs * 0.15f else voiceEnv * 0.9992f + vAbs * 0.0008f

            val targetDuck = if (autoDuckEnabled && voiceEnv > speechThresh) duck else 1.0f
            val alpha = if (targetDuck < duckGain) 0.02f else 0.002f
            duckGain += (targetDuck - duckGain) * alpha

            val musicIdxRaw = i - signedOffsetSamples
            val musicSample: Float = if (musicIdxRaw < 0) {
                0f
            } else if (loopMusic) {
                musicPcm[musicIdxRaw % musicPcm.size].toFloat()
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

            var mixed = vRaw * vGain + musicSample * mBase * duckGain * tailFactor
            if (abs(mixed) > 31800f) {
                mixed = atan(mixed / 31800f) * 31800f
            }
            out[i] = mixed.roundToInt().coerceIn(-32767, 32767).toShort()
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

    fun applyDopplerAndBias(
        samples: ShortArray,
        dopplerIntensity: Float = 0.70f,
        dcBiasOffset: Float = 0f,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceAtLeast(8000)
        val depth = dopplerIntensity.coerceIn(0f, 1f)
        val biasSamples = (dcBiasOffset.coerceIn(-0.2f, 0.2f) * 32767f)
        val len = samples.size
        val maxDelay = (sr * 0.018 * depth).toDouble()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val progress = i.toDouble() / len.coerceAtLeast(1)
            val env = sin(PI * progress)
            val delay = maxDelay * (1.0 - env)
            val srcPos = (i.toDouble() - delay).coerceIn(0.0, (len - 1).toDouble())
            val idx0 = srcPos.toInt()
            val idx1 = (idx0 + 1).coerceAtMost(len - 1)
            val frac = srcPos - idx0
            val interp = samples[idx0] * (1.0 - frac) + samples[idx1] * frac
            val ampSweep = if (depth > 0.01f) (1.0 - depth * 0.35 + depth * 0.35 * env) else 1.0
            val mixed = interp * ampSweep + biasSamples
            out[i] = mixed.roundToInt().coerceIn(-32767, 32767).toShort()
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
