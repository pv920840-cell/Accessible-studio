package com.example.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Block transforms and an in-place runner for the one-press tools on a recording held in memory.
 *
 * The old one-press chains allocated a whole new array for every step (peak lift, noise cleaner,
 * roll-off, compressor, end lift, limiter), so a nine minute stereo take needed fourteen buffers
 * the size of the recording at once and ran the phone out of memory. These steps work on the same
 * buffer a block at a time, and the only whole-size allocation is the one working copy that keeps
 * the original intact for Undo.
 */
object MemorySafeChain {

    const val BLOCK = 65536

    /** Multiplies every sample by [gain], in place. */
    class GainBlock(private val gain: Double) : StreamingAudioFile.BlockTransform {
        override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
            if (gain == 1.0) return
            for (i in 0 until count) {
                buf[i] = (buf[i] * gain).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    /**
     * The same compressor [BroadcastChain.compressor] runs, carrying its envelope from block to
     * block so a join is not a reset. The detector follows average power.
     */
    class CompressorBlock(
        private val thresholdDb: Double,
        private val floorDb: Double,
        private val ratio: Double,
        private val attackMs: Double,
        private val releaseMs: Double,
        private val makeupDb: Double
    ) : StreamingAudioFile.BlockTransform {
        private var attack = 0.0
        private var release = 0.0
        private var configuredRate = -1
        private var envelope = 0.0
        private val makeup = 10.0.pow(makeupDb / 20.0)

        override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
            val sr = sampleRate.coerceIn(8000, 96000).toDouble()
            if (configuredRate != sampleRate) {
                configuredRate = sampleRate
                attack = 1.0 - kotlin.math.exp(-1.0 / (sr * attackMs / 1000.0).coerceAtLeast(1.0))
                release = 1.0 - kotlin.math.exp(-1.0 / (sr * releaseMs / 1000.0).coerceAtLeast(1.0))
            }
            for (i in 0 until count) {
                val level = buf[i].toDouble() / 32767.0
                val power = level * level
                envelope += (power - envelope) * (if (power > envelope) attack else release)
                val levelDb = 10.0 * log10(envelope.coerceAtLeast(1e-18))
                val gainDb = when {
                    levelDb <= floorDb -> 0.0
                    levelDb <= thresholdDb -> 0.0
                    else -> -(levelDb - thresholdDb) * (1.0 - 1.0 / ratio)
                }
                val gain = 10.0.pow(gainDb / 20.0) * makeup
                var scaled = buf[i] * gain
                if (scaled > KNEE || scaled < -KNEE) {
                    val span = 32767.0 - KNEE
                    scaled = if (scaled > 0) {
                        KNEE + span * kotlin.math.atan((scaled - KNEE) / span) * (2.0 / kotlin.math.PI)
                    } else {
                        -(KNEE + span * kotlin.math.atan((-scaled - KNEE) / span) * (2.0 / kotlin.math.PI))
                    }
                }
                buf[i] = scaled.roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        companion object {
            private const val KNEE = 30000.0
        }
    }

    /** Runs [transforms] over [samples] in place, one block at a time, reporting progress. */
    fun runInPlace(
        samples: ShortArray,
        sampleRate: Int,
        transforms: List<StreamingAudioFile.BlockTransform>,
        onProgress: (Int) -> Unit = {}
    ) {
        if (samples.isEmpty()) return
        val buf = ShortArray(minOf(BLOCK, samples.size))
        var pos = 0
        var last = -1
        while (pos < samples.size) {
            val count = minOf(buf.size, samples.size - pos)
            System.arraycopy(samples, pos, buf, 0, count)
            for (t in transforms) t.process(buf, count, sampleRate)
            System.arraycopy(buf, 0, samples, pos, count)
            pos += count
            val pct = ((pos.toLong() * 100L) / samples.size).toInt()
            if (pct != last) {
                last = pct
                onProgress(pct)
            }
        }
    }

    /**
     * Holds [samples] under a ceiling with the look-ahead limiter, in place. The limiter delays the
     * sound by its five millisecond look, so the result is written that far behind the read point
     * and the tail is flushed at the end. No second buffer is made.
     */
    fun limitInPlace(samples: ShortArray, sampleRate: Int, ceilingDb: Float) {
        if (samples.isEmpty()) return
        val limiter = StudioVoiceChain.PeakLimiter(sampleRate, ceilingDb)
        val look = ((StudioVoiceChain.LIMIT_LOOKAHEAD_MS / 1000.0) * sampleRate.coerceIn(8000, 96000)).toInt().coerceAtLeast(1)
        var write = 0
        for (i in samples.indices) {
            val held = limiter.push(samples[i].toDouble())
            if (!held.isNaN() && write < samples.size) {
                samples[write] = StudioVoiceChain.quantise(held)
                write++
            }
        }
        for (held in limiter.finish()) {
            if (write < samples.size) {
                samples[write] = StudioVoiceChain.quantise(held)
                write++
            }
        }
        if (write < samples.size) {
            java.util.Arrays.fill(samples, write, samples.size, 0.toShort())
        }
    }
}
