package com.example.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

/**
 * The video audio processors.
 *
 * Every tool here works on the video's finished sound: the camera sound, the narration, the music
 * and the effects, already mixed together. It runs at export, after the Studio Voice chain and
 * before the file is written. Nothing here cuts or moves the picture.
 *
 * The chain runs in one fixed order, which is the order the cards are listed in:
 * gain and peak, repairs, gate, tone, compressor, voice style, pitch, room and echo, fades,
 * limiter, loudness. A tool that is off is skipped and costs nothing.
 */
data class VideoAudioToolSettings(
    // Every tool below is off until Apply is pressed on its card, and Remove takes it off again.
    // Tone
    val eqApplied: Boolean = false,
    val eqGainsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f),
    // Compressor
    val compressorApplied: Boolean = false,
    val compThresholdDb: Float = -18f,
    val compRatio: Float = 3f,
    val compAttackMs: Float = 10f,
    val compReleaseMs: Float = 150f,
    val compMakeupDb: Float = 2f,
    // Limiter
    val limiterApplied: Boolean = false,
    val limiterCeilingDb: Float = -1f,
    // Gate
    val gateApplied: Boolean = false,
    val gateThresholdDb: Float = -45f,
    val gateRatio: Float = 2f,
    // Loudness
    val loudnessApplied: Boolean = false,
    val loudnessTargetLufs: Float = -16f,
    // Peak and gain
    val gainPeakApplied: Boolean = false,
    val peakNormalise: Boolean = false,
    val peakTargetDb: Float = -1f,
    val gainDb: Float = 0f,
    // Pitch
    val pitchApplied: Boolean = false,
    val pitchSemitones: Int = 0,
    // Fades on the finished sound
    val fadesApplied: Boolean = false,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    // Repairs
    val repairHum: Boolean = false,
    val repairDeEss: Boolean = false,
    val repairDeClick: Boolean = false,
    val repairDeCrackle: Boolean = false,
    val repairDeClip: Boolean = false,
    val repairDePlosive: Boolean = false,
    val repairDeWind: Boolean = false,
    val repairDeRoom: Boolean = false,
    // Character voice
    val voiceStyleApplied: Boolean = false,
    val voiceStyleId: String = "",
    // Space
    val spaceApplied: Boolean = false,
    val reverbMix: Float = 0f,
    val echoMix: Float = 0f
) {
    val anyApplied: Boolean
        get() = eqApplied || compressorApplied || limiterApplied || gateApplied ||
            loudnessApplied || gainPeakApplied || pitchApplied || fadesApplied ||
            repairHum || repairDeEss || repairDeClick || repairDeCrackle || repairDeClip ||
            repairDePlosive || repairDeWind || repairDeRoom || voiceStyleApplied || spaceApplied
}

/** What the levels are before and after the processors, so the card can read them out. */
data class VideoAudioLevelReport(
    val beforePeakDb: Float,
    val afterPeakDb: Float,
    val beforeLufs: Float,
    val afterLufs: Float,
    val measuredMs: Long,
    val wholeFile: Boolean
)

object VideoAudioTools {

    const val EQ_BANDS = 7
    val eqBandLabels = listOf("60 Hz", "150 Hz", "400 Hz", "1 kHz", "2.5 kHz", "6 kHz", "15 kHz")

    /** The loudness targets the card offers, in the order they are listed. */
    val loudnessTargets = listOf(
        "YouTube and most video sites" to -14f,
        "Podcast and speech" to -16f,
        "Broadcast television" to -23f
    )

    /** The character voice presets the video card offers, by catalogue id. */
    val voiceStyleIds = listOf(
        "fx_walkie_talkie",
        "fx_vinyl_record",
        "fx_underwater",
        "fx_next_room"
    )

    fun peakDb(pcm: ShortArray): Float {
        if (pcm.isEmpty()) return -96f
        var peak = 0
        for (s in pcm) {
            val v = abs(s.toInt())
            if (v > peak) peak = v
        }
        if (peak <= 0) return -96f
        return (20.0 * log10(peak / 32767.0)).toFloat()
    }

    /** Counts the tools that will actually run, so progress reaches a hundred. */
    fun enabledStepCount(settings: VideoAudioToolSettings, voiceStyle: Boolean): Int {
        var n = 0
        if (settings.gainPeakApplied && settings.gainDb != 0f) n++
        if (settings.gainPeakApplied && settings.peakNormalise) n++
        if (settings.repairHum) n++
        if (settings.repairDeEss) n++
        if (settings.repairDeClick) n++
        if (settings.repairDeCrackle) n++
        if (settings.repairDeClip) n++
        if (settings.repairDePlosive) n++
        if (settings.repairDeWind) n++
        if (settings.repairDeRoom) n++
        if (settings.gateApplied) n++
        if (settings.eqApplied) n++
        if (settings.compressorApplied) n++
        if (voiceStyle) n++
        if (settings.pitchApplied && settings.pitchSemitones != 0) n++
        if (settings.spaceApplied && settings.reverbMix > 0f) n++
        if (settings.spaceApplied && settings.echoMix > 0f) n++
        if (settings.fadesApplied && (settings.fadeInMs > 0L || settings.fadeOutMs > 0L)) n++
        if (settings.limiterApplied) n++
        if (settings.loudnessApplied) n++
        return n
    }

    /**
     * Runs the whole chain. [voiceStyle] is the transform for the chosen character preset; the
     * screen builds it from the effect catalogue, and it is null when no style is chosen.
     */
    fun apply(
        input: ShortArray,
        sampleRate: Int,
        settings: VideoAudioToolSettings,
        voiceStyle: ((ShortArray) -> ShortArray)? = null,
        onProgress: (Int) -> Unit = {}
    ): ShortArray {
        if (input.isEmpty() || !settings.anyApplied) return input
        val sr = sampleRate.coerceAtLeast(8000)
        var pcm = input
        val total = enabledStepCount(settings, voiceStyle != null).coerceAtLeast(1)
        var done = 0
        fun step() {
            done++
            onProgress(((done * 100) / total).coerceIn(0, 100))
        }

        // Level first, so the repairs and the tone work on the sound the file will have.
        if (settings.gainPeakApplied && settings.gainDb != 0f) {
            pcm = StudioAudioProcessor.applyGainDb(pcm, settings.gainDb, null, null, sr)
            step()
        }
        if (settings.gainPeakApplied && settings.peakNormalise) {
            val current = peakDb(pcm)
            if (current > -95f) {
                pcm = StudioAudioProcessor.applyGainDb(pcm, settings.peakTargetDb - current, null, null, sr)
            }
            step()
        }

        // Repairs.
        if (settings.repairHum) {
            // Mains hum sits at 50 Hz in India and Europe and 60 Hz in the Americas. Both notches
            // are narrow enough to leave the voice alone.
            val fifty = StudioAudioProcessor.applyNotchFilter(pcm, 50f, 20f, sr)
            pcm = StudioAudioProcessor.applyNotchFilter(fifty, 60f, 20f, sr)
            step()
        }
        if (settings.repairDeEss) {
            pcm = StudioMasteringDspEngine.applySingleEffect(
                pcm,
                sr,
                StudioDspEffectType.DE_ESSER,
                StudioDspConfig(deEsserFreqHz = 6500f, deEsserThresholdDb = -28f, deEsserReductionDb = 5f)
            )
            step()
        }
        if (settings.repairDeClick) {
            pcm = ModelFreeRepairs.mouthDeClick(pcm, sr, 0.6f).pcm
            step()
        }
        if (settings.repairDeCrackle) {
            pcm = ModelFreeRepairs.deCrackle(pcm, sr, 0.6f).pcm
            step()
        }
        if (settings.repairDeClip) {
            pcm = ModelFreeRepairs.deClip(pcm, sr, 0.7f).pcm
            step()
        }
        if (settings.repairDePlosive) {
            pcm = StudioAudioProcessor.dePlosive(pcm, sr, 0.7f, 80f).pcm
            step()
        }
        if (settings.repairDeWind) {
            pcm = ModelFreeRepairs.deWind(pcm, sr, 0.7f).pcm
            step()
        }
        if (settings.repairDeRoom) {
            pcm = RoomReducer.reduce(pcm, sr, 0.5f)
            step()
        }

        // Gate.
        if (settings.gateApplied) {
            pcm = StudioAudioProcessor.applyExpander(pcm, settings.gateThresholdDb, settings.gateRatio)
            step()
        }

        // Tone.
        if (settings.eqApplied) {
            val gains = if (settings.eqGainsDb.size >= EQ_BANDS) settings.eqGainsDb else
                List(EQ_BANDS) { settings.eqGainsDb.getOrElse(it) { 0f } }
            pcm = StudioAudioProcessor.applyProTone(pcm, gains)
            step()
        }

        // Compressor.
        if (settings.compressorApplied) {
            pcm = BroadcastChain.compressor(
                pcm,
                sr,
                thresholdDb = settings.compThresholdDb.toDouble(),
                floorDb = -70.0,
                ratio = settings.compRatio.toDouble(),
                attackMs = settings.compAttackMs.toDouble(),
                releaseMs = settings.compReleaseMs.toDouble(),
                makeupDb = settings.compMakeupDb.toDouble()
            )
            step()
        }

        // Character voice, after the tone and the compressor so it colours the finished voice.
        if (voiceStyle != null) {
            pcm = voiceStyle(pcm)
            step()
        }

        // Pitch, without changing the length.
        if (settings.pitchApplied && settings.pitchSemitones != 0) {
            pcm = StudioAudioProcessor.applyPitchShift(pcm, settings.pitchSemitones.coerceIn(-12, 12))
            step()
        }

        // Space.
        if (settings.spaceApplied && settings.reverbMix > 0f) {
            pcm = StudioMasteringDspEngine.applySingleEffect(
                pcm,
                sr,
                StudioDspEffectType.CONVOLUTION_REVERB,
                StudioDspConfig(
                    reverbRoomSize = 0.45f,
                    reverbDamping = 0.4f,
                    reverbMix = settings.reverbMix.coerceIn(0f, 1f)
                )
            )
            step()
        }
        if (settings.spaceApplied && settings.echoMix > 0f) {
            pcm = StudioMasteringDspEngine.applySingleEffect(
                pcm,
                sr,
                StudioDspEffectType.STEREO_DELAY,
                StudioDspConfig(
                    delayMs = 260L,
                    delayFeedback = 0.3f,
                    delayMix = settings.echoMix.coerceIn(0f, 1f)
                )
            )
            step()
        }

        // Fades on the finished sound.
        if (settings.fadesApplied && (settings.fadeInMs > 0L || settings.fadeOutMs > 0L)) {
            pcm = applyFades(pcm, sr, settings.fadeInMs, settings.fadeOutMs)
            step()
        }

        // Limiter, then the loudness target last so the target is what the file has.
        if (settings.limiterApplied) {
            pcm = StudioAudioProcessor.applyTruePeakLimiterInPlace(
                pcm.clone(),
                settings.limiterCeilingDb.coerceIn(-6f, 0f),
                80f,
                sr
            )
            step()
        }
        if (settings.loudnessApplied) {
            pcm = StudioAudioProcessor.normalizeLufs(pcm, settings.loudnessTargetLufs, sr)
            step()
        }
        onProgress(100)
        return pcm
    }

    fun applyFades(pcm: ShortArray, sampleRate: Int, fadeInMs: Long, fadeOutMs: Long): ShortArray {
        if (pcm.isEmpty()) return pcm
        val sr = sampleRate.coerceAtLeast(8000)
        val out = pcm.clone()
        val inSamples = ((fadeInMs.coerceAtLeast(0L) * sr) / 1000L).toInt().coerceIn(0, out.size)
        val outSamples = ((fadeOutMs.coerceAtLeast(0L) * sr) / 1000L).toInt().coerceIn(0, out.size)
        for (i in 0 until inSamples) {
            val gain = i.toFloat() / inSamples.toFloat()
            out[i] = (out[i] * gain).toInt().coerceIn(-32767, 32767).toShort()
        }
        for (i in 0 until outSamples) {
            val gain = i.toFloat() / outSamples.toFloat()
            val at = out.size - 1 - i
            if (at < 0) break
            out[at] = (out[at] * gain).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /** Measures the sound before and after the chain, on the whole file or on the part given. */
    fun measure(
        pcm: ShortArray,
        sampleRate: Int,
        settings: VideoAudioToolSettings,
        voiceStyle: ((ShortArray) -> ShortArray)? = null
    ): VideoAudioLevelReport {
        if (pcm.isEmpty()) return VideoAudioLevelReport(-96f, -96f, -96f, -96f, 0L, true)
        val sr = sampleRate.coerceAtLeast(8000)
        val before = peakDb(pcm)
        val beforeLufs = StudioAudioProcessor.computeIntegratedLufs(pcm, sr)
        val after = apply(pcm, sr, settings, voiceStyle)
        return VideoAudioLevelReport(
            beforePeakDb = before,
            afterPeakDb = peakDb(after),
            beforeLufs = beforeLufs,
            afterLufs = StudioAudioProcessor.computeIntegratedLufs(after, sr),
            measuredMs = (pcm.size.toLong() * 1000L) / sr,
            wholeFile = true
        )
    }

    /** The spoken summary of what the chain will do, in the order it does it. */
    fun describe(settings: VideoAudioToolSettings, voiceStyleName: String? = null): String {
        if (!settings.anyApplied) return "No processor is applied."
        val parts = mutableListOf<String>()
        if (settings.gainPeakApplied && settings.gainDb != 0f) parts += "gain %+.1f dB".format(settings.gainDb)
        if (settings.gainPeakApplied && settings.peakNormalise) parts += "peak normalise to %.1f dB".format(settings.peakTargetDb)
        val repairs = mutableListOf<String>()
        if (settings.repairHum) repairs += "hum"
        if (settings.repairDeEss) repairs += "sibilance"
        if (settings.repairDeClick) repairs += "clicks"
        if (settings.repairDeCrackle) repairs += "crackle"
        if (settings.repairDeClip) repairs += "clipping"
        if (settings.repairDePlosive) repairs += "plosives"
        if (settings.repairDeWind) repairs += "wind"
        if (settings.repairDeRoom) repairs += "room"
        if (repairs.isNotEmpty()) parts += "repair " + repairs.joinToString(", ")
        if (settings.gateApplied) parts += "gate below %.0f dB".format(settings.gateThresholdDb)
        if (settings.eqApplied) {
            val moved = settings.eqGainsDb.mapIndexedNotNull { i, g ->
                if (abs(g) >= 0.1f) "%s %+.1f dB".format(eqBandLabels.getOrElse(i) { "band ${i + 1}" }, g) else null
            }
            parts += if (moved.isEmpty()) "equaliser on, flat" else "equaliser " + moved.joinToString(", ")
        }
        if (settings.compressorApplied) {
            parts += "compressor %.0f dB at %.1f to 1".format(settings.compThresholdDb, settings.compRatio)
        }
        if (voiceStyleName != null) parts += "voice style $voiceStyleName"
        if (settings.pitchApplied && settings.pitchSemitones != 0) parts += "pitch %+d semitones, same length".format(settings.pitchSemitones)
        if (settings.spaceApplied && settings.reverbMix > 0f) parts += "room %.0f percent".format(settings.reverbMix * 100f)
        if (settings.spaceApplied && settings.echoMix > 0f) parts += "echo %.0f percent".format(settings.echoMix * 100f)
        if (settings.fadesApplied && settings.fadeInMs > 0L) parts += "fade in %d milliseconds".format(settings.fadeInMs)
        if (settings.fadesApplied && settings.fadeOutMs > 0L) parts += "fade out %d milliseconds".format(settings.fadeOutMs)
        if (settings.limiterApplied) parts += "limiter at %.1f dB".format(settings.limiterCeilingDb)
        if (settings.loudnessApplied) parts += "loudness %.0f LUFS".format(settings.loudnessTargetLufs)
        return parts.joinToString(", ") + "."
    }

    // ---------------------------------------------------------------- saving

    fun encode(s: VideoAudioToolSettings): String {
        val sb = StringBuilder("v1")
        fun b(key: String, value: Boolean) = sb.append(";").append(key).append("=").append(if (value) "1" else "0")
        fun f(key: String, value: Float) = sb.append(";").append(key).append("=").append(value)
        fun l(key: String, value: Long) = sb.append(";").append(key).append("=").append(value)
        b("eq", s.eqApplied)
        b("gainPeak", s.gainPeakApplied)
        b("pitchOn", s.pitchApplied)
        b("fadesOn", s.fadesApplied)
        b("styleOn", s.voiceStyleApplied)
        b("spaceOn", s.spaceApplied)
        sb.append(";eqg=").append(s.eqGainsDb.joinToString(","))
        b("cmp", s.compressorApplied)
        f("cmpT", s.compThresholdDb)
        f("cmpR", s.compRatio)
        f("cmpA", s.compAttackMs)
        f("cmpRel", s.compReleaseMs)
        f("cmpM", s.compMakeupDb)
        b("lim", s.limiterApplied)
        f("limC", s.limiterCeilingDb)
        b("gate", s.gateApplied)
        f("gateT", s.gateThresholdDb)
        f("gateR", s.gateRatio)
        b("loud", s.loudnessApplied)
        f("loudT", s.loudnessTargetLufs)
        b("peak", s.peakNormalise)
        f("peakT", s.peakTargetDb)
        f("gain", s.gainDb)
        sb.append(";pitch=").append(s.pitchSemitones)
        l("fadeIn", s.fadeInMs)
        l("fadeOut", s.fadeOutMs)
        b("hum", s.repairHum)
        b("ess", s.repairDeEss)
        b("click", s.repairDeClick)
        b("crackle", s.repairDeCrackle)
        b("clip", s.repairDeClip)
        b("plosive", s.repairDePlosive)
        b("wind", s.repairDeWind)
        b("room", s.repairDeRoom)
        sb.append(";style=").append(s.voiceStyleId.replace(";", "").replace("=", ""))
        f("reverb", s.reverbMix)
        f("echo", s.echoMix)
        return sb.toString()
    }

    fun decode(raw: String?, base: VideoAudioToolSettings = VideoAudioToolSettings()): VideoAudioToolSettings {
        if (raw.isNullOrBlank() || !raw.startsWith("v1")) return base
        val map = raw.split(";").mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null else part.substring(0, i) to part.substring(i + 1)
        }.toMap()
        fun b(key: String, def: Boolean) = map[key]?.let { it == "1" } ?: def
        fun f(key: String, def: Float) = map[key]?.toFloatOrNull() ?: def
        fun l(key: String, def: Long) = map[key]?.toLongOrNull() ?: def
        fun i(key: String, def: Int) = map[key]?.toIntOrNull() ?: def
        val gains = map["eqg"]?.split(",")?.mapNotNull { it.toFloatOrNull() } ?: base.eqGainsDb
        return base.copy(
            eqApplied = b("eq", base.eqApplied),
            gainPeakApplied = b("gainPeak", base.gainPeakApplied),
            pitchApplied = b("pitchOn", base.pitchApplied),
            fadesApplied = b("fadesOn", base.fadesApplied),
            voiceStyleApplied = b("styleOn", base.voiceStyleApplied),
            spaceApplied = b("spaceOn", base.spaceApplied),
            eqGainsDb = if (gains.size >= EQ_BANDS) gains else base.eqGainsDb,
            compressorApplied = b("cmp", base.compressorApplied),
            compThresholdDb = f("cmpT", base.compThresholdDb),
            compRatio = f("cmpR", base.compRatio),
            compAttackMs = f("cmpA", base.compAttackMs),
            compReleaseMs = f("cmpRel", base.compReleaseMs),
            compMakeupDb = f("cmpM", base.compMakeupDb),
            limiterApplied = b("lim", base.limiterApplied),
            limiterCeilingDb = f("limC", base.limiterCeilingDb),
            gateApplied = b("gate", base.gateApplied),
            gateThresholdDb = f("gateT", base.gateThresholdDb),
            gateRatio = f("gateR", base.gateRatio),
            loudnessApplied = b("loud", base.loudnessApplied),
            loudnessTargetLufs = f("loudT", base.loudnessTargetLufs),
            peakNormalise = b("peak", base.peakNormalise),
            peakTargetDb = f("peakT", base.peakTargetDb),
            gainDb = f("gain", base.gainDb),
            pitchSemitones = i("pitch", base.pitchSemitones),
            fadeInMs = l("fadeIn", base.fadeInMs),
            fadeOutMs = l("fadeOut", base.fadeOutMs),
            repairHum = b("hum", base.repairHum),
            repairDeEss = b("ess", base.repairDeEss),
            repairDeClick = b("click", base.repairDeClick),
            repairDeCrackle = b("crackle", base.repairDeCrackle),
            repairDeClip = b("clip", base.repairDeClip),
            repairDePlosive = b("plosive", base.repairDePlosive),
            repairDeWind = b("wind", base.repairDeWind),
            repairDeRoom = b("room", base.repairDeRoom),
            voiceStyleId = map["style"] ?: base.voiceStyleId,
            reverbMix = f("reverb", base.reverbMix),
            echoMix = f("echo", base.echoMix)
        )
    }
}
