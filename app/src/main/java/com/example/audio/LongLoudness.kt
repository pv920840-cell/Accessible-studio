package com.example.audio

import android.content.Context
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Loudness measurement and normalisation for a recording too long to hold in memory.
 *
 * The stats screen and Quick Normalize used to read the in-memory buffer, which is empty for a
 * long recording, so it showed zeros and refused to work. Everything here reads the work file a
 * chunk at a time, measures both channels as a stereo pair, and applies the gain in floating point
 * through the same look-ahead limiter the short path uses.
 */
object LongLoudness {

    private const val CHUNK = 262144

    data class Stats(val peakDb: Float, val rmsDb: Float, val lufs: Float, val clipped: Boolean)

    fun measure(recording: LongRecording): Stats {
        val rate = recording.sampleRate.coerceIn(8000, 96000)
        val ch = recording.channels.coerceIn(1, 2)
        if (recording.sampleCount <= 0L) return Stats(-96f, -96f, -70f, false)
        val chunkFrames = (CHUNK / ch).coerceAtLeast(1)
        val buffer = ShortArray(chunkFrames * ch)
        val mono = ShortArray(chunkFrames)
        val left = ShortArray(chunkFrames)
        val right = ShortArray(chunkFrames)
        val counter = StudioVoiceChain.LoudnessBlocks(rate)
        var peak = 0
        var sumSq = 0.0
        var frames = 0L
        var position = 0L
        while (position < recording.sampleCount) {
            val wanted = minOf(chunkFrames.toLong(), recording.sampleCount - position).toInt()
            val got = recording.read(position, buffer, wanted)
            if (got <= 0) break
            for (i in 0 until got * ch) {
                val a = abs(buffer[i].toInt())
                if (a > peak) peak = a
                val v = buffer[i].toDouble() / 32768.0
                sumSq += v * v
            }
            if (ch == 2) {
                for (f in 0 until got) {
                    left[f] = buffer[f * 2]
                    right[f] = buffer[f * 2 + 1]
                }
                counter.feedStereo(left, right, got)
            } else {
                for (f in 0 until got) mono[f] = buffer[f]
                counter.feed(mono, got)
            }
            frames += got
            position += got
        }
        val peakDb = if (peak <= 0) -96f else (20.0 * log10(peak / 32767.0)).toFloat()
        val rmsDb = if (frames <= 0L || sumSq <= 0.0) -96f else (10.0 * log10(sumSq / (frames * ch))).toFloat()
        return Stats(peakDb, rmsDb, counter.integratedLufs(), peak >= 32767)
    }

    /** Sets a long recording to [targetLufs] with the same look-ahead limiter the short path uses. */
    fun normalizeLufs(
        context: Context,
        recording: LongRecording,
        targetLufs: Float,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        val rate = recording.sampleRate.coerceIn(8000, 96000)
        val ch = recording.channels.coerceIn(1, 2)
        if (recording.sampleCount <= 0L) return null
        val stats = measure(recording)
        val current = stats.lufs
        if (current <= -68f) return null
        val deltaDb = (targetLufs - current).coerceIn(-24f, 24f)
        val gain = 10.0.pow((deltaDb / 20.0).toDouble())
        val limiters = Array(ch) { StudioVoiceChain.PeakLimiter(rate, -1.0f) }
        val lane = DoubleArray(ch)
        val held = DoubleArray(ch)
        val chunkFrames = (CHUNK / ch).coerceAtLeast(1)
        val buffer = ShortArray(chunkFrames * ch)
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, rate, ch)
            var position = 0L
            var lastPercent = -1
            while (position < recording.sampleCount) {
                val wanted = minOf(chunkFrames.toLong(), recording.sampleCount - position).toInt()
                val got = recording.read(position, buffer, wanted)
                if (got <= 0) break
                var written = 0
                for (f in 0 until got) {
                    for (c in 0 until ch) lane[c] = buffer[f * ch + c].toDouble() * gain
                    var ready = true
                    for (c in 0 until ch) {
                        val limited = limiters[c].push(lane[c])
                        if (limited.isNaN()) ready = false else held[c] = limited
                    }
                    if (!ready) continue
                    for (c in 0 until ch) {
                        buffer[written * ch + c] = StudioVoiceChain.quantise(held[c])
                    }
                    written++
                }
                if (written > 0) writer.append(buffer, written)
                position += got
                val percent = ((position * 100L) / recording.sampleCount).toInt()
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
            val tails = Array(ch) { limiters[it].finish() }
            val tailFrames = tails[0].size
            if (tailFrames > 0) {
                val tail = ShortArray(tailFrames * ch)
                for (f in 0 until tailFrames) {
                    for (c in 0 until ch) tail[f * ch + c] = StudioVoiceChain.quantise(tails[c][f])
                }
                writer.append(tail, tailFrames)
            }
            writer.finish(recording.title)
        } catch (_: Throwable) {
            writer?.close()
            null
        }
    }
}
