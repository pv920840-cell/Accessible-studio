package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * 20 built-in offline Studio Mastering & Vocal DSP processors for Accessible Studio.
 * Runs 100% on-device with zero external plugins, full preset support,
 * sequential multi-effect chains, and real-time chunk preview support.
 */
enum class StudioDspEffectType(
    val id: String,
    val titleEn: String,
    val subtitleEn: String,
    val category: StudioDspCategory,
    val supportsRealtimeChunk: Boolean
) {
    PARAMETRIC_EQ(
        id = "parametric_eq",
        titleEn = "Studio 4-Band Parametric EQ",
        subtitleEn = "Sculpt Low Shelf, Low-Mid, Presence & Air bands cleanly",
        category = StudioDspCategory.EQ_TONE,
        supportsRealtimeChunk = true
    ),
    COMPRESSOR(
        id = "studio_compressor",
        titleEn = "Studio Dynamics Compressor",
        subtitleEn = "Smooth threshold, ratio, attack, release & soft knee control",
        category = StudioDspCategory.DYNAMICS,
        supportsRealtimeChunk = true
    ),
    NOISE_GATE(
        id = "noise_gate",
        titleEn = "Studio Noise Gate",
        subtitleEn = "Silence background hiss & mic room bleed between phrases",
        category = StudioDspCategory.DYNAMICS,
        supportsRealtimeChunk = true
    ),
    SPECTRAL_DENOISE(
        id = "spectral_denoise",
        titleEn = "Spectral Noise Reduction",
        subtitleEn = "Adaptive spectral profile cleaning for fans, AC & hum",
        category = StudioDspCategory.RESTORATION,
        supportsRealtimeChunk = true
    ),
    MULTIBAND_COMPRESSOR(
        id = "multiband_compressor",
        titleEn = "Multiband Compressor",
        subtitleEn = "Independent Low, Mid & High band dynamics control",
        category = StudioDspCategory.DYNAMICS,
        supportsRealtimeChunk = true
    ),
    MASTERING_LIMITER(
        id = "mastering_limiter",
        titleEn = "Mastering Brickwall Limiter",
        subtitleEn = "True-ceiling lookahead protection against digital clipping",
        category = StudioDspCategory.MASTERING,
        supportsRealtimeChunk = true
    ),
    STEREO_DELAY(
        id = "stereo_delay",
        titleEn = "Multi-Tap Studio Delay",
        subtitleEn = "Rhythmic multi-tap echo with warm high-cut feedback damping",
        category = StudioDspCategory.SPACE_MOD,
        supportsRealtimeChunk = true
    ),
    CONVOLUTION_REVERB(
        id = "convolution_reverb",
        titleEn = "Acoustic Convolution Reverb",
        subtitleEn = "Early-reflection impulse + smooth hall tail with damping",
        category = StudioDspCategory.SPACE_MOD,
        supportsRealtimeChunk = false
    ),
    PITCH_CORRECTION(
        id = "pitch_correction",
        titleEn = "Vocal Pitch Correction",
        subtitleEn = "Autocorrelation pitch detection with Chromatic/Major/Minor snap",
        category = StudioDspCategory.VOCAL_PITCH,
        supportsRealtimeChunk = false
    ),
    PITCH_SHIFTER(
        id = "pitch_shifter",
        titleEn = "Formant Pitch Shifter",
        subtitleEn = "Semitone & fine cent pitch shifting without tempo drift",
        category = StudioDspCategory.VOCAL_PITCH,
        supportsRealtimeChunk = false
    ),
    DE_ESSER(
        id = "de_esser",
        titleEn = "Professional De-Esser",
        subtitleEn = "Tame harsh 'S' & 'Sh' sibilance between 4.5–9 kHz",
        category = StudioDspCategory.RESTORATION,
        supportsRealtimeChunk = true
    ),
    MULTIBAND_EQ(
        id = "multiband_eq",
        titleEn = "8-Band Mastering EQ",
        subtitleEn = "Precision 8-band 40 Hz–14 kHz mastering tone shaping",
        category = StudioDspCategory.EQ_TONE,
        supportsRealtimeChunk = true
    ),
    DYNAMIC_EQ(
        id = "dynamic_eq",
        titleEn = "Dynamic Frequency EQ",
        subtitleEn = "Level-triggered resonance taming & dynamic presence boost",
        category = StudioDspCategory.EQ_TONE,
        supportsRealtimeChunk = true
    ),
    STEREO_IMAGER(
        id = "stereo_imager",
        titleEn = "Stereo Imager",
        subtitleEn = "Mid/Side width & presence focus with tight low-end anchor",
        category = StudioDspCategory.MASTERING,
        supportsRealtimeChunk = true
    ),
    ANALOG_SATURATION(
        id = "analog_saturation",
        titleEn = "Analog & Tape Saturation",
        subtitleEn = "Warm tube harmonics, tape bias & smooth top roll-off",
        category = StudioDspCategory.TONE_CHARACTER,
        supportsRealtimeChunk = true
    ),
    VOCAL_HARMONIZER(
        id = "vocal_harmonizer",
        titleEn = "Vocal Harmonizer",
        subtitleEn = "Blend dual pitched harmony voices under dry vocals",
        category = StudioDspCategory.VOCAL_PITCH,
        supportsRealtimeChunk = false
    ),
    VOCAL_DOUBLER(
        id = "vocal_doubler",
        titleEn = "Vocal Doubler",
        subtitleEn = "Thickened micro-detuned & micro-delayed lead vocal stack",
        category = StudioDspCategory.VOCAL_PITCH,
        supportsRealtimeChunk = false
    ),
    HARMONIC_EXCITER(
        id = "harmonic_exciter",
        titleEn = "Harmonic Exciter",
        subtitleEn = "Add crisp upper-frequency harmonic air & vocal sparkle",
        category = StudioDspCategory.TONE_CHARACTER,
        supportsRealtimeChunk = true
    ),
    TRANSIENT_SHAPER(
        id = "transient_shaper",
        titleEn = "Transient Shaper",
        subtitleEn = "Enhance or soften drum/vocal attack punch & sustain tail",
        category = StudioDspCategory.DYNAMICS,
        supportsRealtimeChunk = true
    ),
    MASTERING_MAXIMIZER(
        id = "mastering_maximizer",
        titleEn = "Mastering Maximizer",
        subtitleEn = "Transparent loudness push with -0.3 dBFS brickwall ceiling",
        category = StudioDspCategory.MASTERING,
        supportsRealtimeChunk = true
    );
}

enum class StudioDspCategory(val labelEn: String) {
    EQ_TONE("EQ & Tone"),
    DYNAMICS("Dynamics"),
    RESTORATION("Clean & De-Ess"),
    SPACE_MOD("Space & Delay"),
    VOCAL_PITCH("Vocal & Pitch"),
    TONE_CHARACTER("Warmth & Sheen"),
    MASTERING("Mastering")
}

enum class PitchCorrectionScale(val label: String) {
    CHROMATIC("Chromatic (All Notes)"),
    C_MAJOR("Major Scale (C Major)"),
    A_MINOR("Minor Scale (A Minor)")
}

data class StudioDspConfig(
    // 1. Parametric EQ (4-band)
    val paramLowShelfDb: Float = 2.0f,       // ~100 Hz
    val paramLowMidDb: Float = -1.5f,       // ~350 Hz
    val paramHighMidDb: Float = 2.5f,       // ~2800 Hz
    val paramHighShelfDb: Float = 2.0f,     // ~9000 Hz
    // 2. Studio Compressor
    val compThresholdDb: Float = -16f,
    val compRatio: Float = 4.0f,
    val compAttackMs: Float = 12f,
    val compReleaseMs: Float = 120f,
    val compMakeupDb: Float = 3.5f,
    // 3. Noise Gate
    val gateThresholdDb: Float = -40f,
    val gateAttackMs: Float = 4f,
    val gateReleaseMs: Float = 90f,
    val gateRangeDb: Float = -36f,
    // 4. Spectral Noise Reduction
    val spectralThresholdDb: Float = -34f,
    val spectralReductionDb: Float = 14f,
    // 5. Multiband Compressor
    val mbLowCompDb: Float = -18f,
    val mbMidCompDb: Float = -16f,
    val mbHighCompDb: Float = -18f,
    val mbRatio: Float = 3.2f,
    // 6. Mastering Limiter
    val limiterCeilingDb: Float = -0.5f,
    val limiterReleaseMs: Float = 60f,
    // 7. Multi-Tap Stereo Delay
    val delayMs: Long = 260L,
    val delayFeedback: Float = 0.35f,
    val delayMix: Float = 0.28f,
    // 8. Convolution Reverb
    val reverbRoomSize: Float = 0.58f,
    val reverbDamping: Float = 0.45f,
    val reverbMix: Float = 0.25f,
    val reverbPreDelayMs: Long = 18L,
    // 9. Pitch Correction
    val pitchCorrectStrength: Float = 0.75f,
    val pitchScale: PitchCorrectionScale = PitchCorrectionScale.CHROMATIC,
    // 10. Pitch Shifter
    val pitchShiftSemitones: Float = 0f,
    val pitchShiftMix: Float = 1.0f,
    // 11. De-Esser
    val deEsserFreqHz: Float = 6400f,
    val deEsserThresholdDb: Float = -22f,
    val deEsserReductionDb: Float = 9f,
    // 12. 8-Band Mastering EQ (40, 100, 250, 630, 1.6k, 4k, 8k, 14k)
    val eq8BandsDb: List<Float> = listOf(1.5f, 1.0f, -1.0f, 0.0f, 1.5f, 2.0f, 1.5f, 1.0f),
    // 13. Dynamic EQ
    val dynamicEqFreqHz: Float = 3200f,
    val dynamicEqThresholdDb: Float = -20f,
    val dynamicEqRangeDb: Float = -4.5f,
    // 14. Stereo Imager
    val stereoWidth: Float = 1.35f,
    val stereoLowMonoHz: Float = 180f,
    // 15. Analog & Tape Saturation
    val saturationDrive: Float = 2.2f,
    val saturationWarmth: Float = 0.55f,
    val saturationMix: Float = 0.65f,
    // 16. Vocal Harmonizer
    val harmonyInterval1Semis: Float = 4f,
    val harmonyInterval2Semis: Float = 7f,
    val harmonyMix: Float = 0.35f,
    // 17. Vocal Doubler
    val doublerDetuneCents: Float = 14f,
    val doublerDelayMs: Float = 19f,
    val doublerMix: Float = 0.42f,
    // 18. Harmonic Exciter
    val exciterCrossoverHz: Float = 3200f,
    val exciterDrive: Float = 2.5f,
    val exciterMix: Float = 0.32f,
    // 19. Transient Shaper
    val transientAttack: Float = 0.45f,    // -1..+1
    val transientSustain: Float = -0.10f,  // -1..+1
    // 20. Mastering Maximizer
    val maximizerPushDb: Float = 4.5f,
    val maximizerCeilingDb: Float = -0.3f
)

data class StudioDspChainStep(
    val id: String,
    val effect: StudioDspEffectType,
    val enabled: Boolean = true,
    val config: StudioDspConfig = StudioDspConfig()
)

data class StudioMasteringPreset(
    val id: String,
    val nameEn: String,
    val description: String,
    val steps: List<StudioDspChainStep>
)

object StudioMasteringDspEngine {

    val EQ8_FREQS_HZ = floatArrayOf(40f, 100f, 250f, 630f, 1600f, 4000f, 8000f, 14000f)

    val DEFAULT_PRESETS: List<StudioMasteringPreset> = listOf(
        StudioMasteringPreset(
            id = "podcast_vocal_master",
            nameEn = "Podcast & Narration Pro",
            description = "De-Noise -> De-Esser -> Parametric EQ -> Dynamics Compressor -> Limiter",
            steps = listOf(
                StudioDspChainStep("p1_denoise", StudioDspEffectType.SPECTRAL_DENOISE, config = StudioDspConfig(spectralThresholdDb = -36f, spectralReductionDb = 12f)),
                StudioDspChainStep("p1_deess", StudioDspEffectType.DE_ESSER, config = StudioDspConfig(deEsserFreqHz = 6500f, deEsserThresholdDb = -22f, deEsserReductionDb = 8f)),
                StudioDspChainStep("p1_eq", StudioDspEffectType.PARAMETRIC_EQ, config = StudioDspConfig(paramLowShelfDb = 1.5f, paramLowMidDb = -2.0f, paramHighMidDb = 3.0f, paramHighShelfDb = 2.0f)),
                StudioDspChainStep("p1_comp", StudioDspEffectType.COMPRESSOR, config = StudioDspConfig(compThresholdDb = -16f, compRatio = 3.5f, compMakeupDb = 3.5f)),
                StudioDspChainStep("p1_limit", StudioDspEffectType.MASTERING_LIMITER, config = StudioDspConfig(limiterCeilingDb = -0.5f))
            )
        ),
        StudioMasteringPreset(
            id = "warm_analog_master",
            nameEn = "Warm Analog Master",
            description = "Tape Saturation -> Multiband Comp -> 8-Band Mastering EQ -> Maximizer",
            steps = listOf(
                StudioDspChainStep("p2_sat", StudioDspEffectType.ANALOG_SATURATION, config = StudioDspConfig(saturationDrive = 2.0f, saturationWarmth = 0.65f, saturationMix = 0.55f)),
                StudioDspChainStep("p2_mb", StudioDspEffectType.MULTIBAND_COMPRESSOR),
                StudioDspChainStep("p2_eq8", StudioDspEffectType.MULTIBAND_EQ),
                StudioDspChainStep("p2_max", StudioDspEffectType.MASTERING_MAXIMIZER, config = StudioDspConfig(maximizerPushDb = 4.0f, maximizerCeilingDb = -0.3f))
            )
        ),
        StudioMasteringPreset(
            id = "singing_vocal_polish",
            nameEn = "Studio Singing Vocal",
            description = "Pitch Correction -> Doubler -> De-Esser -> Convolution Reverb",
            steps = listOf(
                StudioDspChainStep("p3_tune", StudioDspEffectType.PITCH_CORRECTION, config = StudioDspConfig(pitchCorrectStrength = 0.7f)),
                StudioDspChainStep("p3_dbl", StudioDspEffectType.VOCAL_DOUBLER, config = StudioDspConfig(doublerMix = 0.35f)),
                StudioDspChainStep("p3_deess", StudioDspEffectType.DE_ESSER),
                StudioDspChainStep("p3_verb", StudioDspEffectType.CONVOLUTION_REVERB, config = StudioDspConfig(reverbRoomSize = 0.55f, reverbMix = 0.24f))
            )
        ),
        StudioMasteringPreset(
            id = "punch_clarity_master",
            nameEn = "Punch & Sparkle Master",
            description = "Transient Shaper -> Harmonic Exciter -> Stereo Imager -> Maximizer",
            steps = listOf(
                StudioDspChainStep("p4_trans", StudioDspEffectType.TRANSIENT_SHAPER, config = StudioDspConfig(transientAttack = 0.45f, transientSustain = -0.05f)),
                StudioDspChainStep("p4_exc", StudioDspEffectType.HARMONIC_EXCITER, config = StudioDspConfig(exciterMix = 0.28f)),
                StudioDspChainStep("p4_img", StudioDspEffectType.STEREO_IMAGER, config = StudioDspConfig(stereoWidth = 1.45f)),
                StudioDspChainStep("p4_max", StudioDspEffectType.MASTERING_MAXIMIZER, config = StudioDspConfig(maximizerPushDb = 4.5f, maximizerCeilingDb = -0.3f))
            )
        )
    )

    fun applySingleEffect(
        samples: ShortArray,
        effect: StudioDspEffectType,
        config: StudioDspConfig = StudioDspConfig(),
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val sr = sampleRate.coerceIn(8000, 96000)
        return when (effect) {
            StudioDspEffectType.PARAMETRIC_EQ -> applyParametricEq4Band(samples, config, sr)
            StudioDspEffectType.COMPRESSOR -> applyStudioCompressor(samples, config, sr)
            StudioDspEffectType.NOISE_GATE -> applyNoiseGate(samples, config, sr)
            StudioDspEffectType.SPECTRAL_DENOISE -> AdaptiveSpectralDenoiser.processOffline(
                samples = samples,
                sampleRate = sr,
                channels = 1,
                params = SpectralDenoiseParams(
                    thresholdDb = config.spectralThresholdDb,
                    reductionDb = config.spectralReductionDb,
                    smoothing = 0.55f,
                    voiceDialogueFocus = true,
                    bypass = false
                )
            )
            StudioDspEffectType.MULTIBAND_COMPRESSOR -> applyMultibandCompressor(samples, config, sr)
            StudioDspEffectType.MASTERING_LIMITER -> applyBrickwallLimiter(samples, config.limiterCeilingDb, config.limiterReleaseMs, sr)
            StudioDspEffectType.STEREO_DELAY -> applyMultiTapDelay(samples, config, sr)
            StudioDspEffectType.CONVOLUTION_REVERB -> applyConvolutionStyleReverb(samples, config, sr)
            StudioDspEffectType.PITCH_CORRECTION -> applyVocalPitchCorrection(samples, config, sr)
            StudioDspEffectType.PITCH_SHIFTER -> applyFormantPitchShifter(samples, config.pitchShiftSemitones, config.pitchShiftMix, sr)
            StudioDspEffectType.DE_ESSER -> applyDeEsser(samples, config, sr)
            StudioDspEffectType.MULTIBAND_EQ -> applyMultibandEq8Band(samples, config, sr)
            StudioDspEffectType.DYNAMIC_EQ -> applyDynamicEq(samples, config, sr)
            StudioDspEffectType.STEREO_IMAGER -> applyStereoImagerMonoFocus(samples, config, sr)
            StudioDspEffectType.ANALOG_SATURATION -> applyAnalogTapeSaturation(samples, config, sr)
            StudioDspEffectType.VOCAL_HARMONIZER -> applyVocalHarmonizer(samples, config, sr)
            StudioDspEffectType.VOCAL_DOUBLER -> applyVocalDoubler(samples, config, sr)
            StudioDspEffectType.HARMONIC_EXCITER -> applyHarmonicExciter(samples, config, sr)
            StudioDspEffectType.TRANSIENT_SHAPER -> applyTransientShaper(samples, config, sr)
            StudioDspEffectType.MASTERING_MAXIMIZER -> applyMasteringMaximizer(samples, config, sr)
        }
    }

    fun applyEffectChain(
        samples: ShortArray,
        chain: List<StudioDspChainStep>,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (samples.isEmpty() || chain.isEmpty()) return samples
        var current = samples
        for (step in chain) {
            if (!step.enabled) continue
            current = applySingleEffect(current, step.effect, step.config, sampleRate)
        }
        return current
    }

    /**
     * Genuine interleaved stereo Mid/Side width processor (`L, R, L, R...`).
     */
    fun applyStereoImagerInterleaved(
        interleavedStereo: ShortArray,
        width: Float = 1.35f,
        lowMonoHz: Float = 180f,
        sampleRate: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (interleavedStereo.size < 2) return interleavedStereo
        val sr = sampleRate.coerceIn(8000, 96000)
        val out = ShortArray(interleavedStereo.size)
        val safeWidth = width.coerceIn(0f, 2.0f)
        val alpha = (2.0 * PI * lowMonoHz.coerceIn(60f, 400f) / sr).let { x -> (x / (x + 1.0)) }
        var lowMidLp = 0.0
        var lowSideLp = 0.0

        var i = 0
        while (i + 1 < interleavedStereo.size) {
            val l = interleavedStereo[i].toDouble()
            val r = interleavedStereo[i + 1].toDouble()
            val mid = 0.5 * (l + r)
            val side = 0.5 * (l - r)
            lowMidLp += alpha * (mid - lowMidLp)
            lowSideLp += alpha * (side - lowSideLp)
            val highSide = side - lowSideLp
            val shapedSide = lowSideLp * min(1f, safeWidth * 0.35f) + highSide * safeWidth
            val outL = (mid + shapedSide).roundToInt().coerceIn(-32767, 32767).toShort()
            val outR = (mid - shapedSide).roundToInt().coerceIn(-32767, 32767).toShort()
            out[i] = outL
            out[i + 1] = outR
            i += 2
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 1. Studio 4-Band Parametric Equalizer
    // -------------------------------------------------------------------------
    fun applyParametricEq4Band(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val f = toFloatBuffer(input)
        applyBiquadInPlace(f, BiquadCoeffs.lowShelf(sr, 100.0, 0.707, config.paramLowShelfDb.toDouble()))
        applyBiquadInPlace(f, BiquadCoeffs.peaking(sr, 350.0, 1.1, config.paramLowMidDb.toDouble()))
        applyBiquadInPlace(f, BiquadCoeffs.peaking(sr, 2800.0, 1.15, config.paramHighMidDb.toDouble()))
        applyBiquadInPlace(f, BiquadCoeffs.highShelf(sr, 9000.0, 0.707, config.paramHighShelfDb.toDouble()))
        return toShortArray(f)
    }

    // -------------------------------------------------------------------------
    // 2. Studio Dynamics Compressor (soft knee, attack/release, makeup)
    // -------------------------------------------------------------------------
    fun applyStudioCompressor(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val f = toFloatBuffer(input)
        processCompressorInPlace(
            buf = f,
            thresholdDb = config.compThresholdDb.coerceIn(-48f, -1f),
            ratio = config.compRatio.coerceIn(1.1f, 20f),
            attackMs = config.compAttackMs.coerceIn(0.5f, 150f),
            releaseMs = config.compReleaseMs.coerceIn(15f, 1000f),
            kneeDb = 6f,
            makeupDb = config.compMakeupDb.coerceIn(-6f, 18f),
            sr = sr
        )
        return toShortArray(f)
    }

    // -------------------------------------------------------------------------
    // 3. Studio Noise Gate (threshold + hysteresis + attack/release envelope)
    // -------------------------------------------------------------------------
    fun applyNoiseGate(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val out = ShortArray(input.size)
        val openThresh = dbToLinear(config.gateThresholdDb.coerceIn(-70f, -10f))
        val closeThresh = openThresh * 0.72f
        val rangeFloor = dbToLinear(config.gateRangeDb.coerceIn(-60f, -6f))
        val attCoeff = exp(-1.0 / (max(0.5f, config.gateAttackMs) * 0.001 * sr))
        val relCoeff = exp(-1.0 / (max(10f, config.gateReleaseMs) * 0.001 * sr))
        val holdSamples = (0.045 * sr).toInt()

        var env = 0.0
        var gateGain = 1.0
        var isOpen = false
        var holdCount = 0

        for (i in input.indices) {
            val s = input[i] / 32768.0
            val absS = abs(s)
            env = if (absS > env) 0.15 * absS + 0.85 * env else 0.0015 * absS + 0.9985 * env
            if (env >= openThresh) {
                isOpen = true
                holdCount = holdSamples
            } else if (holdCount > 0) {
                holdCount--
            } else if (env < closeThresh) {
                isOpen = false
            }
            val target = if (isOpen) 1.0 else rangeFloor.toDouble()
            gateGain = if (target > gateGain) {
                attCoeff * gateGain + (1.0 - attCoeff) * target
            } else {
                relCoeff * gateGain + (1.0 - relCoeff) * target
            }
            out[i] = (input[i] * gateGain).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 5. Multiband Compressor (3-Band split -> per-band comp -> phase-aligned sum)
    // -------------------------------------------------------------------------
    fun applyMultibandCompressor(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val dry = toFloatBuffer(input)
        val low = dry.copyOf()
        val high = dry.copyOf()
        applyBiquadInPlace(low, BiquadCoeffs.lowPass(sr, 260.0, 0.707))
        applyBiquadInPlace(high, BiquadCoeffs.highPass(sr, 3400.0, 0.707))

        val mid = FloatArray(dry.size) { idx ->
            dry[idx] - low[idx] - high[idx]
        }

        val ratio = config.mbRatio.coerceIn(1.2f, 12f)
        processCompressorInPlace(low, config.mbLowCompDb, ratio, 18f, 140f, 5f, 1.5f, sr)
        processCompressorInPlace(mid, config.mbMidCompDb, ratio, 10f, 110f, 5f, 2.0f, sr)
        processCompressorInPlace(high, config.mbHighCompDb, ratio, 5f, 80f, 5f, 1.5f, sr)

        val summed = FloatArray(dry.size) { idx -> low[idx] + mid[idx] + high[idx] }
        return toShortArray(summed)
    }

    // -------------------------------------------------------------------------
    // 6. Mastering Brickwall Limiter (lookahead gain limiting)
    // -------------------------------------------------------------------------
    fun applyBrickwallLimiter(
        input: ShortArray,
        ceilingDb: Float = -0.5f,
        releaseMs: Float = 60f,
        sr: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (input.isEmpty()) return input
        val ceiling = dbToLinear(ceilingDb.coerceIn(-12f, -0.05f)).toDouble()
        val lookaheadSamples = (sr * 0.002).toInt().coerceIn(8, 160)
        val relCoeff = exp(-1.0 / (max(10f, releaseMs) * 0.001 * sr))
        val delayLine = DoubleArray(lookaheadSamples)
        val out = ShortArray(input.size)

        var wp = 0
        var gain = 1.0
        for (i in input.indices) {
            val x = input[i] / 32768.0
            delayLine[wp] = x
            val readPos = (wp + 1) % lookaheadSamples
            val delayed = delayLine[readPos]
            wp = readPos

            val peak = max(abs(x), abs(delayed))
            val desiredGain = if (peak > ceiling && peak > 1e-9) ceiling / peak else 1.0
            gain = if (desiredGain < gain) {
                desiredGain
            } else {
                min(1.0, relCoeff * gain + (1.0 - relCoeff) * desiredGain)
            }
            val limited = (delayed * gain).coerceIn(-ceiling, ceiling)
            out[i] = (limited * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 7. Multi-Tap Studio Delay (3 taps + damped feedback)
    // -------------------------------------------------------------------------
    fun applyMultiTapDelay(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val baseDelaySamples = (config.delayMs.coerceIn(40L, 1200L) * sr / 1000L).toInt()
        val tap2 = (baseDelaySamples * 0.66f).toInt().coerceAtLeast(1)
        val tap3 = (baseDelaySamples * 1.33f).toInt().coerceAtLeast(1)
        val tailLen = baseDelaySamples * 2
        val totalOutLen = input.size + min(tailLen, sr * 2)
        val buf = FloatArray(totalOutLen)
        val feedback = config.delayFeedback.coerceIn(0f, 0.8f)
        val mix = config.delayMix.coerceIn(0f, 0.9f)
        var lpState = 0f

        for (i in 0 until totalOutLen) {
            val dry = if (i < input.size) input[i].toFloat() else 0f
            val d1 = if (i >= baseDelaySamples) buf[i - baseDelaySamples] else 0f
            val d2 = if (i >= tap2) buf[i - tap2] else 0f
            val d3 = if (i >= tap3) buf[i - tap3] else 0f
            val wetRaw = 0.55f * d1 + 0.30f * d2 + 0.15f * d3
            lpState += 0.35f * (wetRaw - lpState) // Warm tape feedback damping
            val fbSample = (dry + lpState * feedback).coerceIn(-32767f, 32767f)
            buf[i] = fbSample
        }

        val out = ShortArray(input.size)
        for (i in input.indices) {
            val dry = input[i].toFloat()
            val wet = buf[i] - dry
            val mixed = dry * (1f - mix * 0.35f) + wet * mix
            out[i] = mixed.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 8. Acoustic Convolution Reverb (Early Reflections IR + Schroeder Tank)
    // -------------------------------------------------------------------------
    fun applyConvolutionStyleReverb(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val size = config.reverbRoomSize.coerceIn(0.15f, 0.98f)
        val damping = config.reverbDamping.coerceIn(0.05f, 0.9f)
        val mix = config.reverbMix.coerceIn(0f, 0.85f)
        val preDelaySamples = (config.reverbPreDelayMs.coerceIn(0L, 120L) * sr / 1000L).toInt()

        // Early reflection IR taps (scaled by room size)
        val erTapMs = intArrayOf(7, 13, 19, 29, 41, 59)
        val erGains = floatArrayOf(0.32f, 0.26f, 0.21f, 0.17f, 0.13f, 0.09f)
        val erOffsets = erTapMs.map { ((it * (0.6f + size * 0.8f)) * sr / 1000f).toInt().coerceAtLeast(1) + preDelaySamples }
        val maxEr = erOffsets.maxOrNull() ?: 1
        val erLine = FloatArray(maxEr + 2)
        var erWp = 0

        // 4 Schroeder damped combs + 2 allpass diffusers
        val scale = sr / 44100f
        val combLengths = intArrayOf(1116, 1277, 1422, 1617).map { ((it * (0.65f + size * 0.6f)) * scale).toInt().coerceAtLeast(32) }
        val combs = combLengths.map { FloatArray(it) }
        val combIdx = IntArray(combLengths.size)
        val combFilter = FloatArray(combLengths.size)
        val feedback = (0.72f + size * 0.20f).coerceAtMost(0.93f)

        val apLengths = intArrayOf(225, 556).map { (it * scale).toInt().coerceAtLeast(16) }
        val aps = apLengths.map { FloatArray(it) }
        val apIdx = IntArray(apLengths.size)

        val out = ShortArray(input.size)
        for (i in input.indices) {
            val dry = input[i] / 32768f
            erLine[erWp] = dry
            var erSum = 0f
            for (t in erOffsets.indices) {
                val rp = (erWp - erOffsets[t] + erLine.size) % erLine.size
                erSum += erLine[rp] * erGains[t]
            }
            erWp = (erWp + 1) % erLine.size

            var lateSum = 0f
            val feed = dry * 0.45f + erSum * 0.55f
            for (c in combs.indices) {
                val buf = combs[c]
                val idx = combIdx[c]
                val y = buf[idx]
                combFilter[c] = y * (1f - damping) + combFilter[c] * damping
                buf[idx] = feed + combFilter[c] * feedback
                combIdx[c] = (idx + 1) % buf.size
                lateSum += y
            }
            var diffused = lateSum * 0.25f
            for (a in aps.indices) {
                val buf = aps[a]
                val idx = apIdx[a]
                val bufOut = buf[idx]
                val v = diffused + bufOut * 0.5f
                buf[idx] = v
                diffused = bufOut - v * 0.5f
                apIdx[a] = (idx + 1) % buf.size
            }

            val wet = (erSum * 0.45f + diffused * 0.75f).coerceIn(-1f, 1f)
            val blended = (dry * (1f - mix * 0.35f) + wet * mix).coerceIn(-1f, 1f)
            out[i] = (blended * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 9. Vocal Pitch Correction (Autocorrelation pitch detect + scale snap)
    // -------------------------------------------------------------------------
    fun applyVocalPitchCorrection(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        if (input.size < 512) return input
        val strength = config.pitchCorrectStrength.coerceIn(0f, 1f)
        if (strength <= 0.01f) return input

        val hop = (sr * 0.022).toInt().coerceIn(256, 1200)
        val winSize = hop * 2
        val outAcc = FloatArray(input.size)
        val winAcc = FloatArray(input.size)
        val minLag = (sr / 480).coerceAtLeast(20)
        val maxLag = (sr / 80).coerceAtMost(winSize / 2 - 1)

        var pos = 0
        while (pos < input.size) {
            val end = min(pos + winSize, input.size)
            val frameLen = end - pos
            if (frameLen < 64) break

            val detectedHz = estimateFundamentalHz(input, pos, frameLen, sr, minLag, maxLag)
            val ratio = if (detectedHz != null && detectedHz in 75f..520f) {
                val midi = 69.0 + 12.0 * (ln(detectedHz / 440.0) / ln(2.0))
                val snappedMidi = snapMidiToScale(midi, config.pitchScale)
                val semitoneDelta = (snappedMidi - midi) * strength
                2.0.pow(semitoneDelta / 12.0).toFloat().coerceIn(0.75f, 1.35f)
            } else {
                1.0f
            }

            for (k in 0 until frameLen) {
                val hann = (0.5 * (1.0 - cos(2.0 * PI * k / (frameLen - 1).coerceAtLeast(1)))).toFloat()
                val srcPos = pos + (k * ratio).coerceIn(0f, (frameLen - 1).toFloat())
                val i0 = srcPos.toInt().coerceIn(0, input.size - 1)
                val i1 = (i0 + 1).coerceAtMost(input.size - 1)
                val frac = srcPos - i0
                val sample = input[i0] * (1f - frac) + input[i1] * frac
                outAcc[pos + k] += sample * hann
                winAcc[pos + k] += hann
            }
            pos += hop
        }

        val out = ShortArray(input.size)
        for (i in input.indices) {
            val w = winAcc[i]
            val valOut = if (w > 1e-4f) outAcc[i] / w else input[i].toFloat()
            out[i] = valOut.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 10. Formant-Friendly Overlap-Add Pitch Shifter
    // -------------------------------------------------------------------------
    fun applyFormantPitchShifter(
        input: ShortArray,
        semitones: Float,
        mix: Float = 1.0f,
        sr: Int = StudioAudioProcessor.SAMPLE_RATE
    ): ShortArray {
        if (input.isEmpty() || abs(semitones) < 0.05f) return input
        val factor = 2.0.pow(semitones.coerceIn(-12f, 12f) / 12.0).toFloat()
        val grainSize = (sr * 0.040).toInt().coerceIn(512, 2400)
        val hop = grainSize / 2
        val shifted = FloatArray(input.size)
        val weight = FloatArray(input.size)

        var pos = 0
        while (pos < input.size) {
            for (k in 0 until grainSize) {
                val outIdx = pos + k
                if (outIdx >= input.size) break
                val hann = (0.5 * (1.0 - cos(2.0 * PI * k / (grainSize - 1)))).toFloat()
                val readF = pos + ((k - grainSize * 0.5f) * factor + grainSize * 0.5f)
                val safeRead = readF.coerceIn(0f, (input.size - 1).toFloat())
                val i0 = safeRead.toInt()
                val i1 = (i0 + 1).coerceAtMost(input.size - 1)
                val frac = safeRead - i0
                val sample = input[i0] * (1f - frac) + input[i1] * frac
                shifted[outIdx] += sample * hann
                weight[outIdx] += hann
            }
            pos += hop
        }

        val safeMix = mix.coerceIn(0f, 1f)
        val out = ShortArray(input.size)
        for (i in input.indices) {
            val wet = if (weight[i] > 1e-4f) shifted[i] / weight[i] else input[i].toFloat()
            val mixed = input[i] * (1f - safeMix) + wet * safeMix
            out[i] = mixed.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 11. Professional De-Esser (Split-Band Sibilance Sidechain)
    // -------------------------------------------------------------------------
    fun applyDeEsser(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val dry = toFloatBuffer(input)
        val sib = dry.copyOf()
        applyBiquadInPlace(sib, BiquadCoeffs.bandPass(sr, config.deEsserFreqHz.coerceIn(3500f, 10000f).toDouble(), 1.8))

        val threshold = dbToLinear(config.deEsserThresholdDb.coerceIn(-40f, -4f)).toDouble()
        val maxAttenDb = config.deEsserReductionDb.coerceIn(1f, 18f).toDouble()
        val attCoeff = exp(-1.0 / (0.002 * sr))
        val relCoeff = exp(-1.0 / (0.045 * sr))

        var env = 0.0
        val out = ShortArray(input.size)
        for (i in dry.indices) {
            val s = sib[i].toDouble()
            val absS = abs(s)
            env = if (absS > env) attCoeff * env + (1.0 - attCoeff) * absS else relCoeff * env + (1.0 - relCoeff) * absS
            val reduction = if (env > threshold && env > 1e-9) {
                val overDb = 20.0 * log10(env / threshold)
                val cutDb = min(maxAttenDb, overDb * 0.75)
                10.0.pow(-cutDb / 20.0)
            } else {
                1.0
            }
            val cleaned = (dry[i] - sib[i] * (1.0 - reduction)) * 32767.0
            out[i] = cleaned.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 12. 8-Band Mastering Equalizer
    // -------------------------------------------------------------------------
    fun applyMultibandEq8Band(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val f = toFloatBuffer(input)
        val gains = config.eq8BandsDb
        for (idx in EQ8_FREQS_HZ.indices) {
            val g = gains.getOrElse(idx) { 0f }.coerceIn(-12f, 12f).toDouble()
            if (abs(g) < 0.05) continue
            val freq = EQ8_FREQS_HZ[idx].toDouble().coerceAtMost(sr * 0.44)
            val coeffs = when (idx) {
                0 -> BiquadCoeffs.lowShelf(sr, freq, 0.75, g)
                EQ8_FREQS_HZ.lastIndex -> BiquadCoeffs.highShelf(sr, freq, 0.75, g)
                else -> BiquadCoeffs.peaking(sr, freq, 1.35, g)
            }
            applyBiquadInPlace(f, coeffs)
        }
        return toShortArray(f)
    }

    // -------------------------------------------------------------------------
    // 13. Dynamic EQ (level-dependent cut/boost on target band)
    // -------------------------------------------------------------------------
    fun applyDynamicEq(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val dry = toFloatBuffer(input)
        val band = dry.copyOf()
        applyBiquadInPlace(band, BiquadCoeffs.bandPass(sr, config.dynamicEqFreqHz.coerceIn(120f, 12000f).toDouble(), 1.4))

        val thresh = dbToLinear(config.dynamicEqThresholdDb.coerceIn(-45f, -3f)).toDouble()
        val maxRangeDb = config.dynamicEqRangeDb.coerceIn(-12f, 12f).toDouble()
        val att = exp(-1.0 / (0.008 * sr))
        val rel = exp(-1.0 / (0.090 * sr))
        var env = 0.0

        val out = ShortArray(input.size)
        for (i in dry.indices) {
            val a = abs(band[i].toDouble())
            env = if (a > env) att * env + (1.0 - att) * a else rel * env + (1.0 - rel) * a
            val gainDelta = if (env > thresh) {
                val ratioNorm = ((20.0 * log10(env / thresh)) / 12.0).coerceIn(0.0, 1.0)
                10.0.pow((maxRangeDb * ratioNorm) / 20.0) - 1.0
            } else {
                0.0
            }
            val sample = (dry[i] + band[i] * gainDelta) * 32767.0
            out[i] = sample.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 14. Stereo Imager (Mono-compatible upper-band width & presence focus)
    // -------------------------------------------------------------------------
    fun applyStereoImagerMonoFocus(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val dry = toFloatBuffer(input)
        val low = dry.copyOf()
        applyBiquadInPlace(low, BiquadCoeffs.lowPass(sr, config.stereoLowMonoHz.coerceIn(60f, 350f).toDouble(), 0.707))
        val widthBoost = ((config.stereoWidth.coerceIn(0f, 2.0f) - 1.0f) * 0.45f).coerceIn(-0.4f, 0.5f)
        val apDelay = (sr * 0.0045).toInt().coerceIn(24, 300)
        val buf = FloatArray(apDelay)
        var wp = 0

        val out = ShortArray(input.size)
        for (i in dry.indices) {
            val hi = dry[i] - low[i]
            val delayed = buf[wp]
            buf[wp] = hi + delayed * 0.28f
            wp = (wp + 1) % buf.size
            val sideDecor = delayed - hi * 0.28f
            val shaped = low[i] + hi + sideDecor * widthBoost
            out[i] = (shaped * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 15. Analog & Tape Saturation
    // -------------------------------------------------------------------------
    fun applyAnalogTapeSaturation(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val drive = config.saturationDrive.coerceIn(1.0f, 8.0f).toDouble()
        val warmth = config.saturationWarmth.coerceIn(0f, 1f).toDouble()
        val mix = config.saturationMix.coerceIn(0f, 1f).toDouble()
        val normDenom = tanh(drive).coerceAtLeast(0.1)
        val rolloffCutoff = (16000.0 - warmth * 9500.0).coerceIn(4000.0, 16000.0)
        val alpha = (2.0 * PI * rolloffCutoff / sr).let { it / (it + 1.0) }
        var lp = 0.0

        val out = ShortArray(input.size)
        for (i in input.indices) {
            val x = input[i] / 32768.0
            // Subtle even harmonic bias + soft tanh curve
            val biased = x * drive + 0.06 * warmth * (x * x)
            val sat = tanh(biased) / normDenom
            lp += alpha * (sat - lp)
            val y = x * (1.0 - mix) + lp * mix
            out[i] = (y * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 16. Vocal Harmonizer (Dual Pitch-Shifted Harmony Voices + Dry)
    // -------------------------------------------------------------------------
    fun applyVocalHarmonizer(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val h1 = applyFormantPitchShifter(input, config.harmonyInterval1Semis, 1.0f, sr)
        val h2 = applyFormantPitchShifter(input, config.harmonyInterval2Semis, 1.0f, sr)
        val mix = config.harmonyMix.coerceIn(0.05f, 0.9f)
        val out = ShortArray(input.size)
        for (i in input.indices) {
            val harmony = 0.55f * h1[i] + 0.45f * h2[i]
            val blended = input[i] * (1f - mix * 0.25f) + harmony * mix
            out[i] = blended.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 17. Vocal Doubler (Detuned + Micro-Delayed Haas Double Layer)
    // -------------------------------------------------------------------------
    fun applyVocalDoubler(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val semitones = (config.doublerDetuneCents.coerceIn(2f, 45f) / 100f)
        val shiftedUp = applyFormantPitchShifter(input, semitones, 1.0f, sr)
        val shiftedDown = applyFormantPitchShifter(input, -semitones, 1.0f, sr)
        val delaySamples = (config.doublerDelayMs.coerceIn(6f, 45f) * sr / 1000f).toInt()
        val mix = config.doublerMix.coerceIn(0.05f, 0.85f)

        val out = ShortArray(input.size)
        for (i in input.indices) {
            val dUp = if (i >= delaySamples) shiftedUp[i - delaySamples].toFloat() else 0f
            val dDown = if (i >= delaySamples / 2) shiftedDown[i - delaySamples / 2].toFloat() else 0f
            val dbl = 0.5f * (dUp + dDown)
            val blended = input[i] * (1f - mix * 0.2f) + dbl * mix
            out[i] = blended.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 18. Harmonic Exciter (High-Band Harmonic Sheen Generator)
    // -------------------------------------------------------------------------
    fun applyHarmonicExciter(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val dry = toFloatBuffer(input)
        val hi = dry.copyOf()
        applyBiquadInPlace(hi, BiquadCoeffs.highPass(sr, config.exciterCrossoverHz.coerceIn(1500f, 8000f).toDouble(), 0.707))
        val drive = config.exciterDrive.coerceIn(1f, 6f)
        val mix = config.exciterMix.coerceIn(0f, 0.8f)

        val out = ShortArray(input.size)
        for (i in dry.indices) {
            val h = hi[i]
            val harmonics = (tanh((h * drive + h * h * 0.4f).toDouble())).toFloat()
            val y = dry[i] + harmonics * mix
            out[i] = (y * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 19. Transient Shaper (Dual Envelope Attack & Sustain Control)
    // -------------------------------------------------------------------------
    fun applyTransientShaper(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val attackGain = config.transientAttack.coerceIn(-1f, 1f).toDouble()
        val sustainGain = config.transientSustain.coerceIn(-1f, 1f).toDouble()

        val fastAtt = exp(-1.0 / (0.002 * sr))
        val fastRel = exp(-1.0 / (0.025 * sr))
        val slowAtt = exp(-1.0 / (0.045 * sr))
        val slowRel = exp(-1.0 / (0.180 * sr))

        var fastEnv = 0.0
        var slowEnv = 0.0
        val out = ShortArray(input.size)

        for (i in input.indices) {
            val x = input[i] / 32768.0
            val ax = abs(x)
            fastEnv = if (ax > fastEnv) fastAtt * fastEnv + (1.0 - fastAtt) * ax else fastRel * fastEnv + (1.0 - fastRel) * ax
            slowEnv = if (ax > slowEnv) slowAtt * slowEnv + (1.0 - slowAtt) * ax else slowRel * slowEnv + (1.0 - slowRel) * ax

            val diff = fastEnv - slowEnv
            val multiplier = if (diff > 0.0) {
                1.0 + attackGain * min(1.5, diff * 12.0)
            } else {
                1.0 + sustainGain * min(1.2, abs(diff) * 10.0)
            }.coerceIn(0.25, 2.2)

            out[i] = (x * multiplier * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    // -------------------------------------------------------------------------
    // 20. Mastering Maximizer (Transparent Loudness Push + Brickwall Ceiling)
    // -------------------------------------------------------------------------
    fun applyMasteringMaximizer(input: ShortArray, config: StudioDspConfig, sr: Int): ShortArray {
        val pushLinear = 10.0.pow(config.maximizerPushDb.coerceIn(0f, 14f) / 20.0)
        val pushed = ShortArray(input.size) { i ->
            val x = (input[i] / 32768.0) * pushLinear
            // Soft shoulder saturation before lookahead brickwall limiting
            val shaped = if (abs(x) > 0.72) {
                val sign = if (x >= 0.0) 1.0 else -1.0
                sign * (0.72 + 0.28 * tanh((abs(x) - 0.72) / 0.28))
            } else {
                x
            }
            (shaped * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return applyBrickwallLimiter(pushed, ceilingDb = config.maximizerCeilingDb, releaseMs = 45f, sr = sr)
    }

    // =========================================================================
    // Internal DSP Building Blocks
    // =========================================================================

    private fun processCompressorInPlace(
        buf: FloatArray,
        thresholdDb: Float,
        ratio: Float,
        attackMs: Float,
        releaseMs: Float,
        kneeDb: Float,
        makeupDb: Float,
        sr: Int
    ) {
        val attCoeff = exp(-1.0 / (max(0.5f, attackMs) * 0.001 * sr))
        val relCoeff = exp(-1.0 / (max(10f, releaseMs) * 0.001 * sr))
        val makeupLin = 10.0.pow(makeupDb / 20.0)
        val halfKnee = kneeDb * 0.5
        var envDb = -90.0

        for (i in buf.indices) {
            val s = abs(buf[i].toDouble()).coerceAtLeast(1e-6)
            val instDb = 20.0 * log10(s)
            envDb = if (instDb > envDb) {
                attCoeff * envDb + (1.0 - attCoeff) * instDb
            } else {
                relCoeff * envDb + (1.0 - relCoeff) * instDb
            }

            val over = envDb - thresholdDb
            val reductionDb = when {
                over <= -halfKnee -> 0.0
                over >= halfKnee -> over * (1.0 - 1.0 / ratio)
                else -> {
                    val x = over + halfKnee
                    (x * x) / (2.0 * kneeDb) * (1.0 - 1.0 / ratio)
                }
            }
            val gain = 10.0.pow(-reductionDb / 20.0) * makeupLin
            buf[i] = (buf[i] * gain).toFloat()
        }
    }

    private fun estimateFundamentalHz(
        samples: ShortArray,
        offset: Int,
        length: Int,
        sr: Int,
        minLag: Int,
        maxLag: Int
    ): Float? {
        var energy = 0.0
        for (i in 0 until length) {
            val s = samples[offset + i].toDouble()
            energy += s * s
        }
        val rms = sqrt(energy / length) / 32768.0
        if (rms < 0.015) return null

        var bestLag = -1
        var bestCorr = 0.0
        val usableMaxLag = min(maxLag, length / 2)
        if (usableMaxLag <= minLag) return null

        for (lag in minLag..usableMaxLag) {
            var sum = 0.0
            var normA = 0.0
            var normB = 0.0
            val count = length - lag
            var idx = 0
            while (idx < count) {
                val a = samples[offset + idx].toDouble()
                val b = samples[offset + idx + lag].toDouble()
                sum += a * b
                normA += a * a
                normB += b * b
                idx += 2
            }
            val denom = sqrt(normA * normB).coerceAtLeast(1e-9)
            val corr = sum / denom
            if (corr > bestCorr) {
                bestCorr = corr
                bestLag = lag
            }
        }
        return if (bestLag > 0 && bestCorr > 0.45) sr.toFloat() / bestLag else null
    }

    private fun snapMidiToScale(midi: Double, scale: PitchCorrectionScale): Double {
        return when (scale) {
            PitchCorrectionScale.CHROMATIC -> midi.roundToInt().toDouble()
            PitchCorrectionScale.C_MAJOR -> snapToIntervals(midi, intArrayOf(0, 2, 4, 5, 7, 9, 11))
            PitchCorrectionScale.A_MINOR -> snapToIntervals(midi, intArrayOf(0, 2, 3, 5, 7, 8, 10), rootOffset = 9)
        }
    }

    private fun snapToIntervals(midi: Double, intervals: IntArray, rootOffset: Int = 0): Double {
        val base = kotlin.math.floor((midi - rootOffset) / 12.0).toInt() * 12 + rootOffset
        var best = midi.roundToInt().toDouble()
        var bestDist = Double.MAX_VALUE
        for (oct in -1..1) {
            for (iv in intervals) {
                val candidate = (base + oct * 12 + iv).toDouble()
                val d = abs(candidate - midi)
                if (d < bestDist) {
                    bestDist = d
                    best = candidate
                }
            }
        }
        return best
    }

    private fun toFloatBuffer(input: ShortArray): FloatArray = FloatArray(input.size) { input[it] / 32768f }

    private fun toShortArray(buf: FloatArray): ShortArray = ShortArray(buf.size) { i ->
        (buf[i] * 32767f).roundToInt().coerceIn(-32767, 32767).toShort()
    }

    private fun dbToLinear(db: Float): Float = 10.0.pow(db / 20.0).toFloat()

    private class BiquadCoeffs(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double
    ) {
        companion object {
            fun lowPass(sr: Int, freq: Double, q: Double): BiquadCoeffs {
                val w0 = 2.0 * PI * freq.coerceIn(20.0, sr * 0.45) / sr
                val alpha = sin(w0) / (2.0 * q)
                val cw = cos(w0)
                val a0 = 1.0 + alpha
                return BiquadCoeffs(
                    b0 = ((1.0 - cw) * 0.5) / a0,
                    b1 = (1.0 - cw) / a0,
                    b2 = ((1.0 - cw) * 0.5) / a0,
                    a1 = (-2.0 * cw) / a0,
                    a2 = (1.0 - alpha) / a0
                )
            }

            fun highPass(sr: Int, freq: Double, q: Double): BiquadCoeffs {
                val w0 = 2.0 * PI * freq.coerceIn(20.0, sr * 0.45) / sr
                val alpha = sin(w0) / (2.0 * q)
                val cw = cos(w0)
                val a0 = 1.0 + alpha
                return BiquadCoeffs(
                    b0 = ((1.0 + cw) * 0.5) / a0,
                    b1 = -(1.0 + cw) / a0,
                    b2 = ((1.0 + cw) * 0.5) / a0,
                    a1 = (-2.0 * cw) / a0,
                    a2 = (1.0 - alpha) / a0
                )
            }

            fun bandPass(sr: Int, freq: Double, q: Double): BiquadCoeffs {
                val w0 = 2.0 * PI * freq.coerceIn(40.0, sr * 0.45) / sr
                val alpha = sin(w0) / (2.0 * q)
                val cw = cos(w0)
                val a0 = 1.0 + alpha
                return BiquadCoeffs(
                    b0 = alpha / a0,
                    b1 = 0.0,
                    b2 = -alpha / a0,
                    a1 = (-2.0 * cw) / a0,
                    a2 = (1.0 - alpha) / a0
                )
            }

            fun peaking(sr: Int, freq: Double, q: Double, gainDb: Double): BiquadCoeffs {
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freq.coerceIn(20.0, sr * 0.45) / sr
                val alpha = sin(w0) / (2.0 * q)
                val cw = cos(w0)
                val a0 = 1.0 + alpha / a
                return BiquadCoeffs(
                    b0 = (1.0 + alpha * a) / a0,
                    b1 = (-2.0 * cw) / a0,
                    b2 = (1.0 - alpha * a) / a0,
                    a1 = (-2.0 * cw) / a0,
                    a2 = (1.0 - alpha / a) / a0
                )
            }

            fun lowShelf(sr: Int, freq: Double, s: Double, gainDb: Double): BiquadCoeffs {
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freq.coerceIn(20.0, sr * 0.45) / sr
                val cw = cos(w0)
                val sw = sin(w0)
                val alpha = sw / 2.0 * sqrt((a + 1.0 / a) * (1.0 / s - 1.0) + 2.0)
                val beta = 2.0 * sqrt(a) * alpha
                val a0 = (a + 1.0) + (a - 1.0) * cw + beta
                return BiquadCoeffs(
                    b0 = (a * ((a + 1.0) - (a - 1.0) * cw + beta)) / a0,
                    b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cw)) / a0,
                    b2 = (a * ((a + 1.0) - (a - 1.0) * cw - beta)) / a0,
                    a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cw)) / a0,
                    a2 = ((a + 1.0) + (a - 1.0) * cw - beta) / a0
                )
            }

            fun highShelf(sr: Int, freq: Double, s: Double, gainDb: Double): BiquadCoeffs {
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freq.coerceIn(20.0, sr * 0.45) / sr
                val cw = cos(w0)
                val sw = sin(w0)
                val alpha = sw / 2.0 * sqrt((a + 1.0 / a) * (1.0 / s - 1.0) + 2.0)
                val beta = 2.0 * sqrt(a) * alpha
                val a0 = (a + 1.0) - (a - 1.0) * cw + beta
                return BiquadCoeffs(
                    b0 = (a * ((a + 1.0) + (a - 1.0) * cw + beta)) / a0,
                    b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cw)) / a0,
                    b2 = (a * ((a + 1.0) + (a - 1.0) * cw - beta)) / a0,
                    a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cw)) / a0,
                    a2 = ((a + 1.0) - (a - 1.0) * cw - beta) / a0
                )
            }
        }
    }

    private fun applyBiquadInPlace(buf: FloatArray, c: BiquadCoeffs) {
        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0
        for (i in buf.indices) {
            val x0 = buf[i].toDouble()
            val y0 = c.b0 * x0 + c.b1 * x1 + c.b2 * x2 - c.a1 * y1 - c.a2 * y2
            x2 = x1
            x1 = x0
            y2 = y1
            y1 = y0
            buf[i] = y0.toFloat()
        }
    }
}
