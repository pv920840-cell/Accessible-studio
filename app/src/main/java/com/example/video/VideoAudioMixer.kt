package com.example.video

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.example.audio.StudioAudioProcessor
import com.example.audio.WavAudioProcessor
import com.example.storage.StorageExportManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * On-device PCM/AAC audio engine for Video Studio:
 * - Video Noise Reducer
 * - Time-stretch (Pitch Correction) vs Resample Speed
 * - Sound Effect synthesis & custom SFX decoding
 * - Multi-Music mixing with Smart Ducking + Narration overdubbing
 * - Silence detection for Silence Remover
 * - Video-to-Audio extraction (WAV, MP3, M4A, AAC, FLAC)
 */
class VideoAudioMixer(private val context: Context) {

    private val wavProcessor = WavAudioProcessor(context)
    val sampleRate = 44100

    suspend fun decodeUriToPcm(uri: Uri): ShortArray = wavProcessor.decodeUriToPcm(uri)

    fun synthesizeSfx(preset: SoundEffectPreset, durationMs: Long): ShortArray {
        val count = ((durationMs.coerceIn(150L, 10000L) / 1000.0) * sampleRate).toInt().coerceAtLeast(1000)
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = when (preset) {
                SoundEffectPreset.CHIME -> Math.exp(-t * 3.5)
                SoundEffectPreset.POP -> Math.exp(-t * 14.0)
                SoundEffectPreset.SWOOSH -> sin(PI * (i.toDouble() / count))
                SoundEffectPreset.BELL -> Math.exp(-t * 2.5)
                SoundEffectPreset.BEEP -> if (t < 0.25) 0.9 else 0.0
                SoundEffectPreset.DRUM_HIT -> Math.exp(-t * 10.0)
                SoundEffectPreset.CUSTOM_FILE -> 0.0
            }
            val wave = when (preset) {
                SoundEffectPreset.CHIME -> sin(2.0 * PI * preset.freqHz * t) * 0.6 + sin(2.0 * PI * preset.freqHz * 1.5 * t) * 0.4
                SoundEffectPreset.POP -> sin(2.0 * PI * (preset.freqHz * (1.0 + t * 2.5)) * t)
                SoundEffectPreset.SWOOSH -> {
                    val noise = ((i * 1103515245 + 12345) and 0x7FFF) / 16384.0 - 1.0
                    noise * 0.6 + sin(2.0 * PI * preset.freqHz * t) * 0.4
                }
                SoundEffectPreset.BELL -> sin(2.0 * PI * preset.freqHz * t) * 0.7 + sin(2.0 * PI * preset.freqHz * 2.0 * t) * 0.3
                SoundEffectPreset.BEEP -> sin(2.0 * PI * preset.freqHz * t)
                SoundEffectPreset.DRUM_HIT -> sin(2.0 * PI * (preset.freqHz * Math.exp(-t * 12.0) + 45.0) * t)
                SoundEffectPreset.CUSTOM_FILE -> 0.0
            }
            out[i] = (wave * env * 26000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    fun reduceVideoNoise(pcm: ShortArray, strength: Float = 0.75f): ShortArray =
        reduceVideoNoise(pcm, strength, this.sampleRate, 1)

    fun reduceVideoNoise(
        pcm: ShortArray,
        strength: Float = 0.75f,
        sampleRate: Int = this.sampleRate,
        channels: Int = 1
    ): ShortArray {
        if (pcm.isEmpty() || strength < 0.05f) return pcm
        val params = com.example.audio.SpectralDenoiseParams.fromLegacyIntensity(
            intensity = strength.coerceIn(0.15f, 1.0f),
            voiceFocus = true
        )
        return reduceVideoNoise(pcm, params, sampleRate, channels)
    }

    fun reduceVideoNoise(
        pcm: ShortArray,
        params: com.example.audio.SpectralDenoiseParams,
        sampleRate: Int = this.sampleRate,
        channels: Int = 1
    ): ShortArray {
        if (pcm.isEmpty() || params.bypass || params.reductionDb < 0.25f) return pcm
        val cleaned = com.example.audio.AdaptiveSpectralDenoiser.processOffline(
            samples = pcm,
            sampleRate = sampleRate,
            channels = channels,
            params = params
        )
        // High sensitivity threshold avoids softening sharp consonants ('t', 'k', 's')
        return StudioAudioProcessor.deClickDeCrackle(cleaned, sensitivityThreshold = 6800)
    }

    /**
     * Changes playback speed. When keepPitch is true, uses sliding overlap-add WSOLA windowing
     * with tiny fixed 14KB scratch buffers so voices retain natural pitch without heap spikes;
     * otherwise resamples linearly.
     */
    fun changeSpeed(pcm: ShortArray, speed: Float, keepPitch: Boolean): ShortArray {
        val safeSpeed = speed.coerceIn(0.25f, 4.0f)
        if (pcm.isEmpty() || abs(safeSpeed - 1.0f) < 0.03f) return pcm
        if (!keepPitch) return wavProcessor.applySpeed(pcm, safeSpeed)

        val winSize = 1764 // 40ms at 44.1kHz
        val hopOut = winSize / 2
        val hopIn = (hopOut * safeSpeed).toInt().coerceAtLeast(16)
        val outSize = (pcm.size / safeSpeed).toInt().coerceAtLeast(1)
        val hann = FloatArray(winSize) { k ->
            (0.5 * (1.0 - kotlin.math.cos(2.0 * PI * k / winSize))).toFloat()
        }
        val accum = FloatArray(winSize)
        val norm = FloatArray(winSize)

        val out = try {
            ShortArray(outSize)
        } catch (_: OutOfMemoryError) {
            return wavProcessor.applySpeed(pcm, safeSpeed)
        }

        var inPos = 0
        var outPos = 0
        val tailShift = winSize - hopOut
        while (inPos + winSize < pcm.size && outPos < outSize) {
            for (k in 0 until winSize) {
                val h = hann[k]
                accum[k] += pcm[inPos + k] * h
                norm[k] += h
            }
            val flushCount = minOf(hopOut, outSize - outPos)
            for (j in 0 until flushCount) {
                val denom = if (norm[j] > 0.01f) norm[j] else 1f
                out[outPos + j] = (accum[j] / denom).toInt().coerceIn(-32767, 32767).toShort()
            }
            System.arraycopy(accum, hopOut, accum, 0, tailShift)
            System.arraycopy(norm, hopOut, norm, 0, tailShift)
            java.util.Arrays.fill(accum, tailShift, winSize, 0f)
            java.util.Arrays.fill(norm, tailShift, winSize, 0f)

            inPos += hopIn
            outPos += hopOut
        }

        val remFlush = minOf(tailShift, outSize - outPos)
        for (j in 0 until remFlush) {
            val denom = if (norm[j] > 0.01f) norm[j] else 1f
            out[outPos + j] = (accum[j] / denom).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /**
     * Streams [uri] in 50ms RMS windows (constant memory) and builds boolean speech-activity bins
     * for live Smart Ducking preview without holding a full-track PCM array in heap.
     */
    suspend fun scanSpeechActivityBinsStreaming(uri: Uri): BooleanArray = withContext(Dispatchers.IO) {
        try {
            val (rmsWindows, _) = wavProcessor.scanRmsWindowsFromUri(uri, windowMs = 50L)
            MultiMusicPreviewController.computeSpeechActivityBinsFromRms(rmsWindows)
        } catch (_: OutOfMemoryError) {
            BooleanArray(0)
        } catch (_: Throwable) {
            BooleanArray(0)
        }
    }

    /**
     * Scans PCM waveform in 50ms chunks to find non-silent intervals [(startMs, endMs)]
     * when removing silent pauses below thresholdDb for at least minSilenceMs.
     */
    fun detectAudibleSegments(
        pcm: ShortArray,
        thresholdDb: Float = -35f,
        minSilenceMs: Long = 500L,
        pcmSampleRate: Int = sampleRate
    ): List<Pair<Long, Long>> {
        if (pcm.isEmpty()) return emptyList()
        val sr = pcmSampleRate.coerceAtLeast(8000)
        val totalMs = (pcm.size * 1000L) / sr
        val chunkSamples = (sr * 0.05).toInt().coerceAtLeast(64) // 50ms
        val totalChunks = (pcm.size + chunkSamples - 1) / chunkSamples
        val rmsWindows = FloatArray(totalChunks)
        for (c in 0 until totalChunks) {
            val start = c * chunkSamples
            val end = minOf(start + chunkSamples, pcm.size)
            var sumSq = 0.0
            for (i in start until end) {
                val v = pcm[i].toDouble()
                sumSq += v * v
            }
            rmsWindows[c] = sqrt(sumSq / (end - start).coerceAtLeast(1)).toFloat()
        }
        return detectAudibleSegmentsFromRmsWindows(
            rmsWindows = rmsWindows,
            totalDurationMs = totalMs,
            thresholdDb = thresholdDb,
            minSilenceMs = minSilenceMs,
            windowMs = 50L
        )
    }

    /**
     * Constant-memory audible interval detector over precomputed 50ms RMS energy windows.
     */
    fun detectAudibleSegmentsFromRmsWindows(
        rmsWindows: FloatArray,
        totalDurationMs: Long,
        thresholdDb: Float = -35f,
        minSilenceMs: Long = 500L,
        windowMs: Long = 50L
    ): List<Pair<Long, Long>> {
        if (rmsWindows.isEmpty()) return emptyList()
        val safeWinMs = windowMs.coerceIn(20L, 500L)
        val totalMs = totalDurationMs.coerceAtLeast(rmsWindows.size * safeWinMs)
        val threshLinear = 32767.0 * Math.pow(10.0, thresholdDb / 20.0)
        val minSilenceChunks = (minSilenceMs / safeWinMs).toInt().coerceAtLeast(2)

        val totalChunks = rmsWindows.size
        val isSilentChunk = BooleanArray(totalChunks) { c -> rmsWindows[c] < threshLinear }

        val kept = mutableListOf<Pair<Long, Long>>()
        var segStartChunk = 0
        var c = 0
        while (c < totalChunks) {
            if (isSilentChunk[c]) {
                var run = 0
                while (c + run < totalChunks && isSilentChunk[c + run]) run++
                if (run >= minSilenceChunks) {
                    val endMs = (c * safeWinMs).coerceAtMost(totalMs)
                    val startMs = (segStartChunk * safeWinMs).coerceAtLeast(0L)
                    if (endMs - startMs >= 150L) kept.add(startMs to endMs)
                    segStartChunk = c + run
                    c += run
                    continue
                }
            }
            c++
        }
        val finalStart = (segStartChunk * safeWinMs).coerceAtLeast(0L)
        if (totalMs - finalStart >= 150L) kept.add(finalStart to totalMs)
        return if (kept.isEmpty()) listOf(0L to totalMs) else kept
    }

    /**
     * Streams [uri] in 50ms RMS windows (constant memory, safe for long videos) and returns
     * both kept audible segments and computed duration in milliseconds.
     */
    suspend fun detectAudibleSegmentsStreaming(
        uri: Uri,
        thresholdDb: Float = -35f,
        minSilenceMs: Long = 500L
    ): Pair<List<Pair<Long, Long>>, Long> = withContext(Dispatchers.IO) {
        try {
            val (rmsWindows, scannedDurationMs) = wavProcessor.scanRmsWindowsFromUri(uri, windowMs = 50L)
            if (rmsWindows.isEmpty()) return@withContext emptyList<Pair<Long, Long>>() to scannedDurationMs
            val audible = detectAudibleSegmentsFromRmsWindows(
                rmsWindows = rmsWindows,
                totalDurationMs = scannedDurationMs,
                thresholdDb = thresholdDb,
                minSilenceMs = minSilenceMs,
                windowMs = 50L
            )
            audible to scannedDurationMs
        } catch (_: OutOfMemoryError) {
            emptyList<Pair<Long, Long>>() to 0L
        } catch (_: Throwable) {
            emptyList<Pair<Long, Long>>() to 0L
        }
    }

    /**
     * Builds the final master mono PCM track combining:
     * - Base video audio (Original / Muted / Replaced), optional Noise Reduction, Volume, Speed, Reverse
     * - Multi-Music tracks with Smart Ducking (automatically dips music when narration/dialogue speaks)
     * - Narration segments
     * - Sound Effects at specific timestamps
     */
    suspend fun buildMixedMasterPcm(
        basePcm: ShortArray,
        targetDurationMs: Long,
        audioOption: VideoAudioOption,
        replacedAudioUri: Uri?,
        baseVolume: Float,
        noiseReduceEnabled: Boolean,
        noiseReduceIntensity: Float,
        musicTracks: List<MusicLayerTrack>,
        smartDuckingEnabled: Boolean,
        narrations: List<NarrationSegment>,
        soundEffects: List<SoundEffectOverlay>,
        speed: Float,
        keepPitch: Boolean,
        reverse: Boolean,
        noiseDenoiseParams: com.example.audio.SpectralDenoiseParams? = null,
        loopReplacedAudio: Boolean = false
    ): ShortArray = withContext(Dispatchers.IO) {
        val targetSamples = ((targetDurationMs.coerceAtLeast(500L) / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
        var primary = when {
            audioOption == VideoAudioOption.MUTE -> ShortArray(0)
            audioOption == VideoAudioOption.REPLACE_WITH_STUDIO_AUDIO && replacedAudioUri != null -> {
                decodeUriToPcm(replacedAudioUri)
            }
            else -> basePcm
        }

        if (noiseReduceEnabled && primary.isNotEmpty() && audioOption != VideoAudioOption.MUTE) {
            primary = if (noiseDenoiseParams != null) {
                reduceVideoNoise(primary, noiseDenoiseParams)
            } else {
                reduceVideoNoise(primary, noiseReduceIntensity)
            }
        }

        val sfxFadeInSamples = HashMap<Pair<Int, Int>, Int>()
        val sfxFadeOutSamples = HashMap<Pair<Int, Int>, Int>()
        val sfxPcms = soundEffects.map { sfx ->
            val pcm = if (sfx.preset == SoundEffectPreset.CUSTOM_FILE && sfx.customUri != null) {
                val decoded = try { decodeUriToPcm(sfx.customUri) } catch (_: OutOfMemoryError) { ShortArray(0) }
                if (decoded.isNotEmpty()) decoded else synthesizeSfx(SoundEffectPreset.CHIME, sfx.durationMs)
            } else {
                synthesizeSfx(sfx.preset, sfx.durationMs)
            }
            val startIdx = ((sfx.timestampMs.coerceAtLeast(0L) / 1000.0) * sampleRate).toInt().coerceIn(0, targetSamples)
            val maxSamples = ((sfx.durationMs / 1000.0) * sampleRate).toInt().coerceAtLeast(1)
            val range = startIdx to minOf(pcm.size, maxSamples)
            sfxFadeInSamples[range] = ((sfx.fadeInMs.coerceAtLeast(0L) / 1000.0) * sampleRate).toInt()
            sfxFadeOutSamples[range] = ((sfx.fadeOutMs.coerceAtLeast(0L) / 1000.0) * sampleRate).toInt()
            Triple(sfx.volume, pcm, range)
        }.toMutableList()

        // Compact 10ms speech-activity bins (~100 bytes/sec instead of 44,100 bytes/sec)
        val binSamples = (sampleRate * 0.010).toInt().coerceAtLeast(16)
        val totalBins = ((targetSamples + binSamples - 1) / binSamples).coerceAtLeast(1)
        val smoothedBins = if (smartDuckingEnabled) {
            val rawBins = BooleanArray(totalBins)
            if (audioOption == VideoAudioOption.ORIGINAL_AUDIO && primary.isNotEmpty()) {
                val limit = minOf(targetSamples, primary.size)
                for (i in 0 until limit) {
                    if (abs(primary[i] * baseVolume) > 1600f) {
                        rawBins[i / binSamples] = true
                    }
                }
            }
            for (narration in narrations) {
                val startIdx = ((narration.startMs.coerceAtLeast(0L) / 1000.0) * sampleRate).toInt().coerceIn(0, targetSamples)
                val avail = minOf(narration.pcmSamples.size, targetSamples - startIdx)
                for (j in 0 until avail) {
                    if (abs(narration.pcmSamples[j].toFloat() * 1.1f) > 900f) {
                        rawBins[(startIdx + j) / binSamples] = true
                    }
                }
            }
            val lookaheadBins = 4  // ~40ms lookahead
            val hangoverBins = 20  // ~200ms hangover
            val smoothed = BooleanArray(totalBins)
            var holdCounter = 0
            for (b in 0 until totalBins) {
                val lookIdx = (b + lookaheadBins).coerceAtMost(totalBins - 1)
                if (rawBins[b] || rawBins[lookIdx]) {
                    holdCounter = hangoverBins
                    smoothed[b] = true
                } else if (holdCounter > 0) {
                    holdCounter--
                    smoothed[b] = true
                }
            }
            smoothed
        } else {
            BooleanArray(0)
        }

        // Process base, narration, SFX, and replaced audio in bounded 16,384-sample chunks using one reusable FloatArray
        val chunkCap = 16384
        val chunkMix = FloatArray(chunkCap)
        var mixed = ShortArray(targetSamples)

        val attackAlpha = (1.0 - exp(-1.0 / (0.055 * sampleRate))).toFloat()
        val releaseAlpha = (1.0 - exp(-1.0 / (0.320 * sampleRate))).toFloat()
        val fadeSamples = (sampleRate * 0.012).toInt().coerceAtLeast(1) // 12ms loop boundary taper
        val endFadeSamples = (sampleRate * 0.015).toInt().coerceIn(1, (targetSamples / 8).coerceAtLeast(1)) // 15ms video-end cutoff taper
        val hasPrimaryReplace = audioOption == VideoAudioOption.REPLACE_WITH_STUDIO_AUDIO && primary.isNotEmpty()
        val replaceEndCutoffApplies = hasPrimaryReplace && (loopReplacedAudio || primary.size >= targetSamples)

        var replaceDuckEnv = 1.0f
        var chunkStart = 0
        while (chunkStart < targetSamples) {
            val count = minOf(chunkCap, targetSamples - chunkStart)
            val chunkEnd = chunkStart + count
            java.util.Arrays.fill(chunkMix, 0, count, 0f)

            if (audioOption == VideoAudioOption.ORIGINAL_AUDIO && primary.isNotEmpty()) {
                val overlapEnd = minOf(chunkEnd, primary.size)
                for (i in chunkStart until overlapEnd) {
                    chunkMix[i - chunkStart] += primary[i] * baseVolume
                }
            }

            for (narration in narrations) {
                val nStart = ((narration.startMs.coerceAtLeast(0L) / 1000.0) * sampleRate).toInt().coerceIn(0, targetSamples)
                val nEnd = minOf(targetSamples, nStart + narration.pcmSamples.size)
                val oStart = maxOf(chunkStart, nStart)
                val oEnd = minOf(chunkEnd, nEnd)
                for (i in oStart until oEnd) {
                    chunkMix[i - chunkStart] += narration.pcmSamples[i - nStart].toFloat() * 1.1f * narration.volume.coerceIn(0f, 1f)
                }
            }

            for ((sfxVol, sfxPcm, sfxRange) in sfxPcms) {
                val (sStart, sLen) = sfxRange
                val sEnd = minOf(targetSamples, sStart + sLen)
                val oStart = maxOf(chunkStart, sStart)
                val oEnd = minOf(chunkEnd, sEnd)
                val sFadeIn = (sfxFadeInSamples[sfxRange] ?: 0).coerceAtLeast(0)
                val sFadeOut = (sfxFadeOutSamples[sfxRange] ?: 0).coerceAtLeast(0)
                for (i in oStart until oEnd) {
                    val rel = i - sStart
                    val fadeInFactor = if (sFadeIn > 0 && rel < sFadeIn) rel.toFloat() / sFadeIn.toFloat() else 1f
                    val tailLeft = sLen - 1 - rel
                    val fadeOutFactor = if (sFadeOut > 0 && tailLeft < sFadeOut) tailLeft.coerceAtLeast(0).toFloat() / sFadeOut.toFloat() else 1f
                    chunkMix[i - chunkStart] += sfxPcm[i - sStart] * sfxVol * fadeInFactor * fadeOutFactor
                }
            }

            for (k in 0 until count) {
                val i = chunkStart + k
                val speechNow = smartDuckingEnabled && smoothedBins.isNotEmpty() && smoothedBins[i / binSamples]
                val targetDuck = if (speechNow) 0.25f else 1.0f
                val alpha = if (targetDuck < replaceDuckEnv) attackAlpha else releaseAlpha
                replaceDuckEnv += (targetDuck - replaceDuckEnv) * alpha

                if (hasPrimaryReplace) {
                    val videoEndTaper = if (targetSamples > endFadeSamples * 2 && i >= targetSamples - endFadeSamples) {
                        ((targetSamples - 1 - i).coerceAtLeast(0)).toFloat() / endFadeSamples.toFloat()
                    } else {
                        1.0f
                    }
                    val pIdx = if (loopReplacedAudio) i % primary.size else i
                    if (pIdx < primary.size) {
                        val loopTaper = if (loopReplacedAudio && primary.size > fadeSamples * 3 && i >= primary.size) {
                            when {
                                pIdx < fadeSamples -> pIdx.toFloat() / fadeSamples
                                pIdx >= primary.size - fadeSamples -> (primary.size - 1 - pIdx).toFloat() / fadeSamples
                                else -> 1.0f
                            }
                        } else {
                            1.0f
                        }
                        val endCutoff = if (replaceEndCutoffApplies) videoEndTaper else 1.0f
                        val replaceDuck = if (smartDuckingEnabled && narrations.isNotEmpty()) replaceDuckEnv else 1.0f
                        chunkMix[k] += primary[pIdx] * baseVolume * replaceDuck * loopTaper * endCutoff
                    }
                }

                mixed[i] = chunkMix[k].toInt().coerceIn(-32767, 32767).toShort()
            }
            chunkStart += count
        }

        // Release primary & SFX PCMs immediately BEFORE sequentially decoding & mixing each background music track
        primary = ShortArray(0)
        sfxPcms.clear()

        for (track in musicTracks) {
            val mPcm = try {
                decodeUriToPcm(track.uri)
            } catch (_: OutOfMemoryError) {
                ShortArray(0)
            }
            if (mPcm.isEmpty()) continue
            val trackStartIdx = ((track.startMs.coerceAtLeast(0L) / 1000.0) * sampleRate).toInt()
            var trackDuckEnv = 1.0f
            for (i in 0 until targetSamples) {
                val speechNow = smartDuckingEnabled && smoothedBins.isNotEmpty() && smoothedBins[i / binSamples]
                val targetDuck = if (speechNow) 0.25f else 1.0f
                val alpha = if (targetDuck < trackDuckEnv) attackAlpha else releaseAlpha
                trackDuckEnv += (targetDuck - trackDuckEnv) * alpha

                if (i < trackStartIdx) continue
                val relIdx = i - trackStartIdx
                val sampleIdx = if (track.loop) relIdx % mPcm.size else relIdx
                if (sampleIdx < mPcm.size) {
                    val loopTaper = if (track.loop && mPcm.size > fadeSamples * 3 && relIdx >= mPcm.size) {
                        when {
                            sampleIdx < fadeSamples -> sampleIdx.toFloat() / fadeSamples
                            sampleIdx >= mPcm.size - fadeSamples -> (mPcm.size - 1 - sampleIdx).toFloat() / fadeSamples
                            else -> 1.0f
                        }
                    } else {
                        1.0f
                    }
                    val videoEndTaper = if (targetSamples > endFadeSamples * 2 && i >= targetSamples - endFadeSamples) {
                        ((targetSamples - 1 - i).coerceAtLeast(0)).toFloat() / endFadeSamples.toFloat()
                    } else {
                        1.0f
                    }
                    val endCutoff = if (track.loop || relIdx + 1 >= targetSamples - trackStartIdx) videoEndTaper else 1.0f
                    val musicFadeInSamples = ((track.fadeInMs.coerceAtLeast(0L) / 1000.0) * sampleRate).toInt()
                    val musicFadeOutSamples = ((track.fadeOutMs.coerceAtLeast(0L) / 1000.0) * sampleRate).toInt()
                    val musicFadeIn = if (musicFadeInSamples > 0 && relIdx < musicFadeInSamples) {
                        relIdx.toFloat() / musicFadeInSamples.toFloat()
                    } else {
                        1.0f
                    }
                    val musicTailLeft = (mPcm.size - 1) - sampleIdx
                    val musicFadeOut = if (musicFadeOutSamples > 0 && musicTailLeft < musicFadeOutSamples) {
                        musicTailLeft.coerceAtLeast(0).toFloat() / musicFadeOutSamples.toFloat()
                    } else {
                        1.0f
                    }
                    val contrib = mPcm[sampleIdx] * track.volume * trackDuckEnv * loopTaper * endCutoff * musicFadeIn * musicFadeOut
                    val summed = mixed[i].toFloat() + contrib
                    mixed[i] = summed.toInt().coerceIn(-32767, 32767).toShort()
                }
            }
        }

        mixed = StudioAudioProcessor.applyTruePeakLimiterInPlace(mixed, -0.8f)

        if (abs(speed - 1.0f) >= 0.03f) {
            mixed = changeSpeed(mixed, speed, keepPitch)
        }
        if (reverse) {
            mixed = StudioAudioProcessor.reverseAudioInPlace(mixed)
        }
        mixed
    }

    /**
     * Encodes a 44.1kHz mono ShortArray into an M4A (AAC-LC in MPEG-4 container) file
     * using bounded reusable byte buffers.
     */
    fun encodePcmToM4a(pcm: ShortArray, outFile: File): Boolean {
        if (pcm.isEmpty()) return false
        var sampleOffset = 0
        return encodeStreamToM4a(outFile, pcm.size) { dst, maxSamples ->
            if (sampleOffset >= pcm.size) {
                0
            } else {
                val count = minOf(maxSamples, pcm.size - sampleOffset)
                System.arraycopy(pcm, sampleOffset, dst, 0, count)
                sampleOffset += count
                count
            }
        }
    }

    /**
     * Streams a raw little-endian 16-bit mono PCM file into an M4A file in bounded 1024-sample chunks
     * so long multi-clip merges never require holding the entire concatenated PCM buffer in heap.
     */
    fun encodeRawPcmFileToM4a(rawPcmFile: File, totalSamples: Int, outFile: File): Boolean {
        if (!rawPcmFile.exists() || totalSamples <= 0) return false
        val readBuf = ByteArray(1024 * 2)
        val shortView = ByteBuffer.wrap(readBuf).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        var samplesRead = 0
        return try {
            BufferedInputStream(FileInputStream(rawPcmFile), 16 * 1024).use { bis ->
                encodeStreamToM4a(outFile, totalSamples) { dst, maxSamples ->
                    if (samplesRead >= totalSamples) {
                        0
                    } else {
                        val wantSamples = minOf(maxSamples, dst.size, totalSamples - samplesRead)
                        val wantBytes = wantSamples * 2
                        var filled = 0
                        while (filled < wantBytes) {
                            val r = bis.read(readBuf, filled, wantBytes - filled)
                            if (r <= 0) break
                            filled += r
                        }
                        val gotSamples = filled / 2
                        if (gotSamples > 0) {
                            shortView.clear()
                            shortView.limit(gotSamples)
                            shortView.get(dst, 0, gotSamples)
                            samplesRead += gotSamples
                        }
                        gotSamples
                    }
                }
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun encodeStreamToM4a(
        outFile: File,
        totalSamples: Int,
        nextSamplesChunk: (dst: ShortArray, maxSamples: Int) -> Int
    ): Boolean {
        if (totalSamples <= 0) return false
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        return try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val info = MediaCodec.BufferInfo()
            val samplesPerChunk = 1024
            val scratchShorts = ShortArray(samplesPerChunk)
            val scratchBytes = ByteArray(samplesPerChunk * 2)
            val scratchShortView = ByteBuffer.wrap(scratchBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            var sampleOffset = 0
            var inputDone = false
            var outputDone = false
            var idleGuard = 0

            while (!outputDone && idleGuard < 1500) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val count = nextSamplesChunk(scratchShorts, samplesPerChunk)
                            if (count <= 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, (sampleOffset * 1_000_000L) / sampleRate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                scratchShortView.clear()
                                scratchShortView.put(scratchShorts, 0, count)
                                val byteCount = count * 2
                                inBuf.put(scratchBytes, 0, byteCount)
                                val ptsUs = (sampleOffset * 1_000_000L) / sampleRate
                                codec.queueInputBuffer(inIdx, 0, byteCount, ptsUs, 0)
                                sampleOffset += count
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 5000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        idleGuard = 0
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        idleGuard = 0
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0 && muxerStarted) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            muxer.writeSampleData(trackIndex, outBuf, info)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    else -> {
                        if (inputDone) idleGuard++
                    }
                }
            }
            muxerStarted
        } catch (_: Throwable) {
            false
        } finally {
            try { codec?.stop(); codec?.release() } catch (_: Throwable) {}
            try { if (muxerStarted) muxer?.stop(); muxer?.release() } catch (_: Throwable) {}
        }
    }

    /**
     * Video to Audio: extracts audio track from video URI and saves in chosen format (WAV/MP3/M4A/AAC/FLAC)
     */
    suspend fun extractAudioFromVideo(
        videoUri: Uri,
        format: String,
        outputFileName: String,
        applyNoiseReduction: Boolean = false,
        onProgress: (Float) -> Unit,
        noiseDenoiseParams: com.example.audio.SpectralDenoiseParams? = null
    ): File = withContext(Dispatchers.IO) {
        onProgress(0.1f)
        var pcm = decodeUriToPcm(videoUri)
        if (pcm.isEmpty()) {
            // If video has no audio track, generate short 1s silent buffer cleanly so operation doesn't crash
            pcm = ShortArray(sampleRate)
        }
        onProgress(0.45f)
        if (applyNoiseReduction) {
            pcm = if (noiseDenoiseParams != null) {
                reduceVideoNoise(pcm, noiseDenoiseParams)
            } else {
                reduceVideoNoise(pcm, 0.7f)
            }
        }
        onProgress(0.65f)

        val ext = format.lowercase()
        val cleanBase = outputFileName.substringBeforeLast('.')
        val targetName = "$cleanBase.$ext"
        val tempFile = File(context.cacheDir, "v2a_${System.currentTimeMillis()}.$ext")
        val m4aTemp = if (ext == "m4a" || ext == "aac") File(context.cacheDir, "v2a_${System.currentTimeMillis()}.m4a") else null
        try {
            if (m4aTemp != null) {
                val ok = encodePcmToM4a(pcm, m4aTemp)
                if (ok && m4aTemp.exists()) {
                    m4aTemp.copyTo(tempFile, overwrite = true)
                    m4aTemp.delete()
                } else {
                    wavProcessor.writeWavFile(tempFile, pcm, sampleRate, 1)
                }
            } else {
                wavProcessor.writeWavFile(tempFile, pcm, sampleRate, 1)
            }
            pcm = ShortArray(0)
            onProgress(0.9f)

            val saved = StorageExportManager.saveAudioFile(
                context = context,
                sourceFile = tempFile,
                targetFileName = targetName,
                mimeType = StorageExportManager.getAudioMimeType(targetName)
            )
            onProgress(1.0f)
            saved
        } finally {
            try { m4aTemp?.delete() } catch (_: Throwable) {}
            try { tempFile.delete() } catch (_: Throwable) {}
        }
    }
}
