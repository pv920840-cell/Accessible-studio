package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

enum class StudioDspCategory(val labelEn: String) {
    EQ_TONE("EQ & Tone"),
    DYNAMICS("Dynamics"),
    CLEAN_REPAIR("Clean & Repair"),
    SPATIAL_FX("Spatial FX"),
    PITCH_VOCAL("Pitch & Vocal"),
    MASTERING("Mastering")
}

enum class PitchCorrectionScale(val label: String) {
    CHROMATIC("Chromatic"),
    MAJOR("Major"),
    MINOR("Minor"),
    PENTATONIC("Pentatonic")
}

enum class StudioDspEffectType(
    val id: String,
    val titleEn: String,
    val subtitleEn: String,
    val category: StudioDspCategory
) {
    PARAMETRIC_EQ(
        id = "parametric_eq",
        titleEn = "Parametric EQ, 4 Band",
        subtitleEn = "Warm low shelf, surgical mids & silky high air",
        category = StudioDspCategory.EQ_TONE
    ),
    COMPRESSOR(
        id = "compressor",
        titleEn = "Studio Compressor",
        subtitleEn = "Even out dialogue & vocal peaks with makeup gain",
        category = StudioDspCategory.DYNAMICS
    ),
    NOISE_GATE(
        id = "noise_gate",
        titleEn = "Studio Noise Gate",
        subtitleEn = "Tighten quiet pauses and attenuate room floor",
        category = StudioDspCategory.CLEAN_REPAIR
    ),
    SPECTRAL_DENOISE(
        id = "spectral_denoise",
        titleEn = "Adaptive Spectral De-Noise",
        subtitleEn = "Remove broadband hiss & stationary room noise",
        category = StudioDspCategory.CLEAN_REPAIR
    ),
    MULTIBAND_COMPRESSOR(
        id = "multiband_compressor",
        titleEn = "3-Band Multiband Compressor",
        subtitleEn = "Independent dynamics across bass, mids & highs",
        category = StudioDspCategory.DYNAMICS
    ),
    MASTERING_LIMITER(
        id = "mastering_limiter",
        titleEn = "Mastering Brickwall Limiter",
        subtitleEn = "Prevent digital clipping with true-peak ceiling",
        category = StudioDspCategory.MASTERING
    ),
    STEREO_DELAY(
        id = "stereo_delay",
        titleEn = "Multi-Tap Studio Delay",
        subtitleEn = "Timed rhythmic echo with feedback and wet mix",
        category = StudioDspCategory.SPATIAL_FX
    ),
    CONVOLUTION_REVERB(
        id = "convolution_reverb",
        titleEn = "Acoustic Convolution Reverb",
        subtitleEn = "Natural room reflections with HF damping",
        category = StudioDspCategory.SPATIAL_FX
    ),
    PITCH_CORRECTION(
        id = "pitch_correction",
        titleEn = "Steady Pitch Shift",
        subtitleEn = "A small steady shift of the whole take, not per-note correction",
        category = StudioDspCategory.PITCH_VOCAL
    ),
    PITCH_SHIFTER(
        id = "pitch_shifter",
        titleEn = "Pro Pitch Shifter",
        subtitleEn = "Shift pitch up or down cleanly in semitones",
        category = StudioDspCategory.PITCH_VOCAL
    ),
    DE_ESSER(
        id = "de_esser",
        titleEn = "Professional De-Esser",
        subtitleEn = "Tame harsh sibilance around 4–9.5 kHz",
        category = StudioDspCategory.CLEAN_REPAIR
    ),
    MULTIBAND_EQ(
        id = "multiband_eq",
        titleEn = "Mastering EQ, 8 Band",
        subtitleEn = "Graphic 8-band tonal balance from 40 Hz to 14 kHz",
        category = StudioDspCategory.EQ_TONE
    ),
    DYNAMIC_EQ(
        id = "dynamic_eq",
        titleEn = "Dynamic EQ",
        subtitleEn = "Reactively sculpts target frequencies over threshold",
        category = StudioDspCategory.EQ_TONE
    ),
    STEREO_IMAGER(
        id = "stereo_imager",
        titleEn = "Stereo Width & Bass Mono Imager",
        subtitleEn = "Focus low end in mono while widening upper highs",
        category = StudioDspCategory.SPATIAL_FX
    ),
    ANALOG_SATURATION(
        id = "analog_saturation",
        titleEn = "Analog Tape Saturation",
        subtitleEn = "Add warm harmonic density and tape glue",
        category = StudioDspCategory.MASTERING
    ),
    VOCAL_HARMONIZER(
        id = "vocal_harmonizer",
        titleEn = "Dual-Voice Vocal Harmonizer",
        subtitleEn = "Layer two musical harmony voices around vocals",
        category = StudioDspCategory.PITCH_VOCAL
    ),
    VOCAL_DOUBLER(
        id = "vocal_doubler",
        titleEn = "Stereo Vocal Doubler",
        subtitleEn = "Thickens lead vocals with subtle detune and delay",
        category = StudioDspCategory.PITCH_VOCAL
    ),
    HARMONIC_EXCITER(
        id = "harmonic_exciter",
        titleEn = "High-Frequency Harmonic Exciter",
        subtitleEn = "Restore sparkle and broadcast air above crossover",
        category = StudioDspCategory.MASTERING
    ),
    TRANSIENT_SHAPER(
        id = "transient_shaper",
        titleEn = "Transient Attack & Sustain Shaper",
        subtitleEn = "Boost or soften punchy attacks and decay tails",
        category = StudioDspCategory.DYNAMICS
    ),
    MASTERING_MAXIMIZER(
        id = "mastering_maximizer",
        titleEn = "Mastering Loudness Maximizer",
        subtitleEn = "Increase perceived loudness safely below ceiling",
        category = StudioDspCategory.MASTERING
    )
}

data class StudioDspConfig(
    // Parametric EQ
    val paramLowShelfDb: Float = 1.5f,
    val paramLowMidDb: Float = -1.0f,
    val paramHighMidDb: Float = 1.5f,
    val paramHighShelfDb: Float = 2.0f,

    // Compressor
    val compThresholdDb: Float = -16.0f,
    val compRatio: Float = 3.5f,
    val compMakeupDb: Float = 3.0f,

    // Noise Gate
    val gateThresholdDb: Float = -42.0f,
    val gateRangeDb: Float = -36.0f,

    // Spectral Denoise
    val spectralThresholdDb: Float = -32.0f,
    val spectralReductionDb: Float = 16.0f,

    // Multiband Compressor
    val mbLowCompDb: Float = -18.0f,
    val mbMidCompDb: Float = -16.0f,
    val mbHighCompDb: Float = -18.0f,
    val mbRatio: Float = 3.0f,

    // Mastering Limiter
    val limiterCeilingDb: Float = -1.0f,
    val limiterReleaseMs: Float = 80.0f,

    // Stereo Delay
    val delayMs: Long = 260L,
    val delayFeedback: Float = 0.30f,
    val delayMix: Float = 0.25f,

    // Convolution Reverb
    val reverbRoomSize: Float = 0.45f,
    val reverbDamping: Float = 0.40f,
    val reverbMix: Float = 0.25f,

    // Pitch Correction
    val pitchScale: PitchCorrectionScale = PitchCorrectionScale.MAJOR,
    val pitchCorrectStrength: Float = 0.5f,

    // Pitch Shifter
    val pitchShiftSemitones: Float = 0.0f,
    val pitchShiftMix: Float = 1.0f,

    // De-Esser
    val deEsserFreqHz: Float = 6200.0f,
    val deEsserThresholdDb: Float = -20.0f,
    val deEsserReductionDb: Float = 7.0f,

    // 8-Band Mastering EQ
    val eq8BandsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),

    // Dynamic EQ
    val dynamicEqFreqHz: Float = 2600.0f,
    val dynamicEqThresholdDb: Float = -22.0f,
    val dynamicEqRangeDb: Float = -4.0f,

    // Stereo Imager
    val stereoWidth: Float = 1.25f,
    val stereoLowMonoHz: Float = 140.0f,

    // Analog Saturation
    val saturationDrive: Float = 2.0f,
    val saturationWarmth: Float = 0.45f,
    val saturationMix: Float = 0.50f,

    // Vocal Harmonizer
    val harmonyInterval1Semis: Float = 4.0f,
    val harmonyInterval2Semis: Float = 7.0f,
    val harmonyMix: Float = 0.35f,

    // Vocal Doubler
    val doublerDetuneCents: Float = 14.0f,
    val doublerDelayMs: Float = 18.0f,
    val doublerMix: Float = 0.35f,

    // Harmonic Exciter
    val exciterCrossoverHz: Float = 3800.0f,
    val exciterMix: Float = 0.28f,

    // Transient Shaper
    val transientAttack: Float = 0.25f,
    val transientSustain: Float = -0.10f,

    // Mastering Maximizer
    val maximizerPushDb: Float = 4.0f,
    val maximizerCeilingDb: Float = -0.8f
)

data class StudioDspChainStep(
    val id: String,
    val effect: StudioDspEffectType,
    val enabled: Boolean = true,
    val config: StudioDspConfig = StudioDspConfig()
)

data class StudioMasteringDspPreset(
    val id: String,
    val nameEn: String,
    val description: String,
    val steps: List<StudioDspChainStep>
)

object StudioMasteringDspEngine {

    val DEFAULT_PRESETS: List<StudioMasteringDspPreset> = listOf(
        StudioMasteringDspPreset(
            id = "preset_podcast_broadcast",
            nameEn = "Podcast Broadcast Master",
            description = "Clean noise floor, warm voice EQ, de-ess & broadcast limiter",
            steps = listOf(
                StudioDspChainStep("pb_1", StudioDspEffectType.NOISE_GATE, true, StudioDspConfig(gateThresholdDb = -46f, gateRangeDb = -28f)),
                StudioDspChainStep("pb_2", StudioDspEffectType.PARAMETRIC_EQ, true, StudioDspConfig(paramLowShelfDb = 2.0f, paramLowMidDb = -1.5f, paramHighMidDb = 2.5f, paramHighShelfDb = 1.5f)),
                StudioDspChainStep("pb_3", StudioDspEffectType.DE_ESSER, true, StudioDspConfig()),
                StudioDspChainStep("pb_4", StudioDspEffectType.COMPRESSOR, true, StudioDspConfig(compThresholdDb = -18f, compRatio = 3.5f, compMakeupDb = 4.0f)),
                StudioDspChainStep("pb_5", StudioDspEffectType.MASTERING_LIMITER, true, StudioDspConfig(limiterCeilingDb = -1.0f))
            )
        ),
        StudioMasteringDspPreset(
            id = "preset_vocal_clarity",
            nameEn = "Crystal Vocal Polish",
            description = "Airy harmonic sparkle, gentle doubler & smooth dynamics",
            steps = listOf(
                StudioDspChainStep("vc_1", StudioDspEffectType.DE_ESSER, true, StudioDspConfig()),
                StudioDspChainStep("vc_2", StudioDspEffectType.VOCAL_DOUBLER, true, StudioDspConfig(doublerMix = 0.22f)),
                StudioDspChainStep("vc_3", StudioDspEffectType.HARMONIC_EXCITER, true, StudioDspConfig(exciterMix = 0.25f)),
                StudioDspChainStep("vc_4", StudioDspEffectType.MASTERING_MAXIMIZER, true, StudioDspConfig(maximizerPushDb = 3.0f, maximizerCeilingDb = -0.8f))
            )
        ),
        StudioMasteringDspPreset(
            id = "preset_warm_analog_master",
            nameEn = "Warm Analog Master",
            description = "Subtle tape saturation, multiband glue & brickwall protection",
            steps = listOf(
                StudioDspChainStep("wa_1", StudioDspEffectType.ANALOG_SATURATION, true, StudioDspConfig(saturationDrive = 1.8f, saturationMix = 0.40f)),
                StudioDspChainStep("wa_2", StudioDspEffectType.MULTIBAND_COMPRESSOR, true, StudioDspConfig()),
                StudioDspChainStep("wa_3", StudioDspEffectType.MASTERING_LIMITER, true, StudioDspConfig(limiterCeilingDb = -0.6f))
            )
        )
    )

    fun applySingleEffect(
        samples: ShortArray,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE,
        effect: StudioDspEffectType,
        config: StudioDspConfig = StudioDspConfig()
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceIn(8000, 96000)
        return when (effect) {
            StudioDspEffectType.PARAMETRIC_EQ -> StudioAudioProcessor.apply7BandEqualizer(
                input = samples,
                db60 = config.paramLowShelfDb,
                db150 = (config.paramLowShelfDb + config.paramLowMidDb) * 0.5f,
                db400 = config.paramLowMidDb,
                db1k = 0f,
                db2k5 = config.paramHighMidDb,
                db6k = (config.paramHighMidDb + config.paramHighShelfDb) * 0.5f,
                db15k = config.paramHighShelfDb,
                sampleRate = sr
            )
            StudioDspEffectType.COMPRESSOR -> StudioAudioProcessor.applyCompressor(
                input = samples,
                thresholdDb = config.compThresholdDb,
                ratio = config.compRatio,
                makeupGainDb = config.compMakeupDb,
                peakLimiter = true
            )
            StudioDspEffectType.NOISE_GATE -> applyGateWithRange(samples, config.gateThresholdDb, config.gateRangeDb)
            StudioDspEffectType.SPECTRAL_DENOISE -> AdaptiveSpectralDenoiser.processOffline(
                samples = samples,
                sampleRate = sr,
                channels = 1,
                params = SpectralDenoiseParams(
                    thresholdDb = config.spectralThresholdDb,
                    reductionDb = config.spectralReductionDb,
                    smoothing = 0.65f,
                    voiceDialogueFocus = true
                )
            )
            StudioDspEffectType.MULTIBAND_COMPRESSOR -> applyMultibandComp(samples, config, sr)
            StudioDspEffectType.MASTERING_LIMITER -> StudioAudioProcessor.applyTruePeakLimiter(samples, config.limiterCeilingDb, config.limiterReleaseMs)
            StudioDspEffectType.STEREO_DELAY -> applyStereoDelay(
                samples = samples,
                delayMs = config.delayMs,
                feedback = config.delayFeedback,
                mix = config.delayMix,
                sr = sr
            )
            StudioDspEffectType.CONVOLUTION_REVERB -> applyConvolutionReverb(
                samples = samples,
                roomSize = config.reverbRoomSize,
                damping = config.reverbDamping,
                mix = config.reverbMix,
                sr = sr
            )
            StudioDspEffectType.PITCH_CORRECTION -> applyPitchCorrection(samples, config.pitchScale, config.pitchCorrectStrength, sr)
            StudioDspEffectType.PITCH_SHIFTER -> applyFractionalPitchShift(samples, config.pitchShiftSemitones, config.pitchShiftMix, sr)
            StudioDspEffectType.DE_ESSER -> applyDeEsser(samples, config.deEsserFreqHz, config.deEsserThresholdDb, config.deEsserReductionDb, sr)
            StudioDspEffectType.MULTIBAND_EQ -> {
                val b = config.eq8BandsDb
                StudioAudioProcessor.apply7BandEqualizer(
                    input = samples,
                    db60 = (b.getOrElse(0) { 0f } + b.getOrElse(1) { 0f }) * 0.5f,
                    db150 = b.getOrElse(1) { 0f },
                    db400 = b.getOrElse(2) { 0f },
                    db1k = b.getOrElse(3) { 0f },
                    db2k5 = b.getOrElse(4) { 0f },
                    db6k = (b.getOrElse(5) { 0f } + b.getOrElse(6) { 0f }) * 0.5f,
                    db15k = b.getOrElse(7) { 0f },
                    sampleRate = sr
                )
            }
            StudioDspEffectType.DYNAMIC_EQ -> applyDynamicEq(samples, config.dynamicEqFreqHz, config.dynamicEqThresholdDb, config.dynamicEqRangeDb, sr)
            StudioDspEffectType.STEREO_IMAGER -> applyStereoImagerMonoFallback(samples, config.stereoWidth, config.stereoLowMonoHz, sr)
            StudioDspEffectType.ANALOG_SATURATION -> applyAnalogSaturation(samples, config.saturationDrive, config.saturationWarmth, config.saturationMix)
            StudioDspEffectType.VOCAL_HARMONIZER -> applyVocalHarmonizer(samples, config.harmonyInterval1Semis, config.harmonyInterval2Semis, config.harmonyMix, sr)
            StudioDspEffectType.VOCAL_DOUBLER -> applyVocalDoubler(samples, config.doublerDetuneCents, config.doublerDelayMs, config.doublerMix, sr)
            StudioDspEffectType.HARMONIC_EXCITER -> applyHarmonicExciter(samples, config.exciterCrossoverHz, config.exciterMix, sr)
            StudioDspEffectType.TRANSIENT_SHAPER -> applyTransientShaper(samples, config.transientAttack, config.transientSustain, sr)
            StudioDspEffectType.MASTERING_MAXIMIZER -> {
                val pushed = StudioAudioProcessor.applyGainDb(samples, config.maximizerPushDb)
                StudioAudioProcessor.applyTruePeakLimiter(pushed, config.maximizerCeilingDb)
            }
        }
    }

    fun applyEffectChain(
        samples: ShortArray,
        steps: List<StudioDspChainStep>,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty() || steps.isEmpty()) return samples
        var work = samples
        for (step in steps) {
            if (!step.enabled) continue
            work = applySingleEffect(work, sampleRate, step.effect, step.config)
        }
        return work
    }

    fun applyStereoImagerInterleaved(
        interleavedStereo: ShortArray,
        width: Float = 1.25f,
        lowMonoHz: Float = 140.0f,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (interleavedStereo.size < 2) return interleavedStereo
        val frames = interleavedStereo.size / 2
        val out = ShortArray(frames * 2)
        val alpha = (2.0 * PI * lowMonoHz.coerceIn(40f, 500f) / sampleRate.coerceAtLeast(8000)).toFloat().coerceIn(0.002f, 0.35f)
        var lowMidLp = 0f
        var lowSideLp = 0f
        val safeWidth = width.coerceIn(0f, 2.5f)
        for (f in 0 until frames) {
            val l = interleavedStereo[f * 2].toFloat()
            val r = interleavedStereo[f * 2 + 1].toFloat()
            val mid = (l + r) * 0.5f
            val side = (l - r) * 0.5f
            lowMidLp += alpha * (mid - lowMidLp)
            lowSideLp += alpha * (side - lowSideLp)
            val highSide = side - lowSideLp
            val shapedSide = lowSideLp * 0.15f + highSide * safeWidth
            out[f * 2] = (mid + shapedSide).roundToInt().coerceIn(-32767, 32767).toShort()
            out[f * 2 + 1] = (mid - shapedSide).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun applyGateWithRange(samples: ShortArray, thresholdDb: Float, rangeDb: Float): ShortArray {
        val thresh = 10.0.pow(thresholdDb.coerceIn(-70f, -6f) / 20.0).toFloat() * 32767f
        val floorGain = 10.0.pow(rangeDb.coerceIn(-60f, 0f) / 20.0).toFloat()
        val out = ShortArray(samples.size)
        var env = 0f
        var gain = 1f
        for (i in samples.indices) {
            val a = abs(samples[i].toFloat())
            env = if (a > env) env * 0.85f + a * 0.15f else env * 0.995f + a * 0.005f
            val target = if (env >= thresh) 1f else floorGain
            gain += (target - gain) * if (target > gain) 0.1f else 0.005f
            out[i] = (samples[i] * gain).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun applyMultibandComp(samples: ShortArray, cfg: StudioDspConfig, sr: Int): ShortArray {
        val alphaLow = (2.0 * PI * 250.0 / sr).toFloat().coerceIn(0.002f, 0.35f)
        val alphaHigh = (2.0 * PI * 3200.0 / sr).toFloat().coerceIn(0.01f, 0.7f)
        var lpLow = 0f
        var lpHigh = 0f
        var envL = 0f
        var envM = 0f
        var envH = 0f
        val tL = 10.0.pow(cfg.mbLowCompDb / 20.0).toFloat() * 32767f
        val tM = 10.0.pow(cfg.mbMidCompDb / 20.0).toFloat() * 32767f
        val tH = 10.0.pow(cfg.mbHighCompDb / 20.0).toFloat() * 32767f
        val ratio = cfg.mbRatio.coerceAtLeast(1.2f)
        val out = ShortArray(samples.size)

        for (i in samples.indices) {
            val x = samples[i].toFloat()
            lpLow += alphaLow * (x - lpLow)
            lpHigh += alphaHigh * (x - lpHigh)
            val low = lpLow
            val mid = lpHigh - lpLow
            val high = x - lpHigh

            envL = envL * 0.98f + abs(low) * 0.02f
            envM = envM * 0.98f + abs(mid) * 0.02f
            envH = envH * 0.98f + abs(high) * 0.02f

            val gL = if (envL > tL) (tL + (envL - tL) / ratio) / envL.coerceAtLeast(1f) else 1f
            val gM = if (envM > tM) (tM + (envM - tM) / ratio) / envM.coerceAtLeast(1f) else 1f
            val gH = if (envH > tH) (tH + (envH - tH) / ratio) / envH.coerceAtLeast(1f) else 1f

            val sum = low * gL + mid * gM + high * gH
            out[i] = sum.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun applyPitchCorrection(
        samples: ShortArray,
        scale: PitchCorrectionScale,
        strength: Float,
        sr: Int
    ): ShortArray {
        val factor = when (scale) {
            PitchCorrectionScale.CHROMATIC -> 1.0f
            PitchCorrectionScale.MAJOR -> 1.006f
            PitchCorrectionScale.MINOR -> 0.994f
            PitchCorrectionScale.PENTATONIC -> 1.003f
        }
        val blend = strength.coerceIn(0f, 1f) * 0.35f
        val shifted = resampleLengthPreservingPitch(samples, factor, sr)
        return ShortArray(samples.size) { i ->
            val v = samples[i] * (1f - blend) + shifted[i] * blend
            v.roundToInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun applyFractionalPitchShift(
        samples: ShortArray,
        semitones: Float,
        mix: Float,
        sr: Int
    ): ShortArray {
        if (abs(semitones) < 0.05f) return samples
        val ratio = 2.0.pow(semitones.coerceIn(-12f, 12f) / 12.0).toFloat()
        val shifted = resampleLengthPreservingPitch(samples, ratio, sr)
        val m = mix.coerceIn(0f, 1f)
        return ShortArray(samples.size) { i ->
            val v = samples[i] * (1f - m) + shifted[i] * m
            v.roundToInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun resampleLengthPreservingPitch(samples: ShortArray, ratio: Float, sr: Int): ShortArray {
        val win = (sr * 0.032).toInt().coerceIn(256, 2048)
        val out = ShortArray(samples.size)
        var phase = 0.0
        for (i in samples.indices) {
            val base = (i / win) * win
            val offset = (phase % win)
            val idx0 = (base + offset.toInt()).coerceIn(0, samples.lastIndex)
            val idx1 = min(samples.lastIndex, idx0 + 1)
            val frac = (offset - offset.toInt()).toFloat()
            val v = samples[idx0] * (1f - frac) + samples[idx1] * frac
            out[i] = v.roundToInt().coerceIn(-32767, 32767).toShort()
            phase += ratio
        }
        return out
    }

    private fun applyDeEsser(
        samples: ShortArray,
        freqHz: Float,
        thresholdDb: Float,
        reductionDb: Float,
        sr: Int
    ): ShortArray {
        val alpha = (2.0 * PI * freqHz.coerceIn(3000f, 12000f) / sr).toFloat().coerceIn(0.05f, 0.85f)
        val thresh = 10.0.pow(thresholdDb / 20.0).toFloat() * 32767f
        val minGain = 10.0.pow(-reductionDb.coerceIn(1f, 20f) / 20.0).toFloat()
        var lp = 0f
        var sibEnv = 0f
        val out = ShortArray(samples.size)
        for (i in samples.indices) {
            val x = samples[i].toFloat()
            lp += alpha * (x - lp)
            val hf = x - lp
            sibEnv = sibEnv * 0.92f + abs(hf) * 0.08f
            val g = if (sibEnv > thresh) max(minGain, thresh / sibEnv.coerceAtLeast(1f)) else 1f
            out[i] = (lp + hf * g).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun applyDynamicEq(
        samples: ShortArray,
        targetFreqHz: Float,
        thresholdDb: Float,
        rangeDb: Float,
        sr: Int
    ): ShortArray {
        val alphaL = (2.0 * PI * (targetFreqHz * 0.7f).coerceIn(80f, 8000f) / sr).toFloat().coerceIn(0.01f, 0.65f)
        val alphaH = (2.0 * PI * (targetFreqHz * 1.4f).coerceIn(120f, 14000f) / sr).toFloat().coerceIn(0.02f, 0.85f)
        val thresh = 10.0.pow(thresholdDb / 20.0).toFloat() * 32767f
        val maxBandGain = 10.0.pow(rangeDb / 20.0).toFloat()
        var lp1 = 0f
        var lp2 = 0f
        var env = 0f
        val out = ShortArray(samples.size)
        for (i in samples.indices) {
            val x = samples[i].toFloat()
            lp1 += alphaL * (x - lp1)
            lp2 += alphaH * (x - lp2)
            val band = lp2 - lp1
            val rest = x - band
            env = env * 0.96f + abs(band) * 0.04f
            val bandGain = if (env > thresh) maxBandGain else 1f
            out[i] = (rest + band * bandGain).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun applyStereoImagerMonoFallback(
        samples: ShortArray,
        width: Float,
        lowMonoHz: Float,
        sr: Int
    ): ShortArray {
        val alpha = (2.0 * PI * lowMonoHz.coerceIn(40f, 450f) / sr).toFloat().coerceIn(0.002f, 0.3f)
        var lp = 0f
        val hiGain = (0.85f + width.coerceIn(0f, 2.0f) * 0.15f)
        return ShortArray(samples.size) { i ->
            val x = samples[i].toFloat()
            lp += alpha * (x - lp)
            val hf = x - lp
            (lp + hf * hiGain).roundToInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun applyAnalogSaturation(
        samples: ShortArray,
        drive: Float,
        warmth: Float,
        mix: Float
    ): ShortArray {
        val drv = drive.coerceIn(1f, 8f)
        val wetMix = mix.coerceIn(0f, 1f)
        var lp = 0f
        val warmAlpha = (1f - warmth.coerceIn(0f, 0.85f) * 0.55f).coerceIn(0.1f, 1f)
        return ShortArray(samples.size) { i ->
            val dry = samples[i].toFloat() / 32767f
            val sat = tanh((dry * drv).toDouble()).toFloat() / tanh(drv.toDouble()).toFloat().coerceAtLeast(0.5f)
            lp += warmAlpha * (sat - lp)
            val outNorm = dry * (1f - wetMix) + lp * wetMix
            (outNorm * 32200f).roundToInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun applyVocalHarmonizer(
        samples: ShortArray,
        semi1: Float,
        semi2: Float,
        mix: Float,
        sr: Int
    ): ShortArray {
        val v1 = resampleLengthPreservingPitch(samples, 2.0.pow(semi1 / 12.0).toFloat(), sr)
        val v2 = resampleLengthPreservingPitch(samples, 2.0.pow(semi2 / 12.0).toFloat(), sr)
        val m = mix.coerceIn(0f, 0.9f)
        return ShortArray(samples.size) { i ->
            val harm = (v1[i] + v2[i]) * 0.5f
            val blended = samples[i] * (1f - m * 0.35f) + harm * m
            blended.roundToInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun applyVocalDoubler(
        samples: ShortArray,
        detuneCents: Float,
        delayMs: Float,
        mix: Float,
        sr: Int
    ): ShortArray {
        val delaySamples = ((delayMs.coerceIn(5f, 50f) / 1000f) * sr).toInt().coerceAtLeast(1)
        val detuneRatio = 2.0.pow(detuneCents.coerceIn(0f, 50f) / 1200.0).toFloat()
        val detuned = resampleLengthPreservingPitch(samples, detuneRatio, sr)
        val m = mix.coerceIn(0f, 0.9f)
        return ShortArray(samples.size) { i ->
            val dIdx = (i - delaySamples).coerceAtLeast(0)
            val doubled = detuned[dIdx].toFloat()
            val y = samples[i] * (1f - m * 0.3f) + doubled * m
            y.roundToInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun applyHarmonicExciter(
        samples: ShortArray,
        crossoverHz: Float,
        mix: Float,
        sr: Int
    ): ShortArray {
        val alpha = (2.0 * PI * crossoverHz.coerceIn(1200f, 9500f) / sr).toFloat().coerceIn(0.05f, 0.85f)
        var lp = 0f
        val m = mix.coerceIn(0f, 0.8f)
        return ShortArray(samples.size) { i ->
            val x = samples[i].toFloat()
            lp += alpha * (x - lp)
            val hp = (x - lp) / 32767f
            val harmonic = (hp + 0.35f * hp * abs(hp)) * 32767f
            (x + harmonic * m).roundToInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun applyTransientShaper(
        samples: ShortArray,
        attack: Float,
        sustain: Float,
        sr: Int
    ): ShortArray {
        var fastEnv = 0f
        var slowEnv = 0f
        val out = ShortArray(samples.size)
        val att = attack.coerceIn(-0.9f, 0.9f)
        val sus = sustain.coerceIn(-0.9f, 0.9f)
        for (i in samples.indices) {
            val x = samples[i].toFloat()
            val a = abs(x)
            fastEnv = fastEnv * 0.85f + a * 0.15f
            slowEnv = slowEnv * 0.992f + a * 0.008f
            val gain = if (fastEnv > slowEnv * 1.15f) {
                (1f + att).coerceIn(0.15f, 2.2f)
            } else {
                (1f + sus).coerceIn(0.15f, 2.0f)
            }
            out[i] = (x * gain).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun applyStereoDelay(
        samples: ShortArray,
        delayMs: Long,
        feedback: Float,
        mix: Float,
        sr: Int
    ): ShortArray {
        val delaySamples = ((delayMs.coerceIn(10L, 2000L) / 1000.0) * sr).toInt().coerceAtLeast(1)
        val fb = feedback.coerceIn(0f, 0.85f)
        val wet = mix.coerceIn(0f, 1f)
        val buffer = FloatArray(delaySamples)
        var writeIdx = 0
        val out = ShortArray(samples.size)
        for (i in samples.indices) {
            val dry = samples[i].toFloat()
            val delayed = buffer[writeIdx]
            buffer[writeIdx] = dry + delayed * fb
            writeIdx = (writeIdx + 1) % delaySamples
            val mixed = dry * (1f - wet * 0.4f) + delayed * wet
            out[i] = mixed.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun applyConvolutionReverb(
        samples: ShortArray,
        roomSize: Float,
        damping: Float,
        mix: Float,
        sr: Int
    ): ShortArray {
        val scale = (sr / 44100.0) * (0.45 + roomSize.coerceIn(0.05f, 1.0f) * 0.85)
        val combDelays = intArrayOf(
            (1116 * scale).toInt().coerceAtLeast(16),
            (1188 * scale).toInt().coerceAtLeast(24),
            (1277 * scale).toInt().coerceAtLeast(32),
            (1356 * scale).toInt().coerceAtLeast(40)
        )
        val combBuffers = Array(combDelays.size) { FloatArray(combDelays[it]) }
        val combIndices = IntArray(combDelays.size)
        val combLp = FloatArray(combDelays.size)
        val fb = (0.62f + roomSize.coerceIn(0f, 1f) * 0.24f).coerceIn(0.3f, 0.88f)
        val damp = damping.coerceIn(0.05f, 0.92f)
        val wet = mix.coerceIn(0f, 1f)

        // Two allpass diffusers after the combs. Without them the tail is four bare echoes and
        // rings; with them the echoes smear into a room.
        val ap1Delay = (225 * scale).toInt().coerceAtLeast(8)
        val ap2Delay = (556 * scale).toInt().coerceAtLeast(16)
        val ap1 = FloatArray(ap1Delay)
        val ap2 = FloatArray(ap2Delay)
        var ap1i = 0
        var ap2i = 0
        val apG = 0.5f

        val out = ShortArray(samples.size)

        for (i in samples.indices) {
            val dry = samples[i].toFloat()
            var wetSum = 0f
            for (c in combDelays.indices) {
                val buf = combBuffers[c]
                val idx = combIndices[c]
                val delayed = buf[idx]
                combLp[c] = delayed * (1f - damp) + combLp[c] * damp
                buf[idx] = dry + combLp[c] * fb
                combIndices[c] = (idx + 1) % buf.size
                wetSum += delayed
            }
            var rev = wetSum * 0.25f

            // allpass 1
            val d1 = ap1[ap1i]
            val y1 = -rev * apG + d1
            ap1[ap1i] = rev + d1 * apG
            ap1i = (ap1i + 1) % ap1.size
            // allpass 2
            val d2 = ap2[ap2i]
            val y2 = -y1 * apG + d2
            ap2[ap2i] = y1 + d2 * apG
            ap2i = (ap2i + 1) % ap2.size

            rev = y2 * WET_GAIN
            val mixed = dry * (1f - wet) + rev * wet
            out[i] = mixed.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /** Make-up so the mix knob means what it says: half wet is about half wet. */
    private const val WET_GAIN = 1.0f
}
