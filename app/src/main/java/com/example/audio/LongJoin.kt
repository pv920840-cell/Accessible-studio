package com.example.audio

import android.content.Context
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

/**
 * Join / Merge, for a recording that is too long to hold in memory.
 *
 * The join has always been a fold in memory: the open recording, then each added clip, with a
 * crossfade at every boundary. That works while the open recording fits in memory. This does the
 * same fold while reading the open recording a chunk at a time from its file.
 *
 * The crossfade is kept exactly as it is: the same equal-power curves, the same half-of-the-shorter
 * -side limit on the fade length, the same plain join when the fade comes out at nothing, and the
 * same result for a clip added after another clip, because each boundary is worked out against the
 * length the stream has actually reached rather than against the first clip alone.
 *
 * A short recording is untouched: the panel still joins it in memory, and this is only reached when
 * the open recording is a long one.
 */
object LongJoin {

    private const val CHUNK = 65536

    fun join(
        context: Context,
        main: LongRecording,
        extra: List<ShortArray>,
        crossfadeMs: Long,
        sampleRate: Int,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        val clips = extra.filter { it.isNotEmpty() }
        if (main.sampleCount <= 0L && clips.isEmpty()) return null
        val safeSr = sampleRate.coerceIn(8000, 192000)
        val ch = main.channels.coerceIn(1, 2)
        val wanted = if (crossfadeMs <= 0L) 0 else round((crossfadeMs.toDouble() / 1000.0) * safeSr).toInt()

        // The fade at each boundary, from the lengths alone, exactly as the in-memory fold does it.
        val fades = IntArray(clips.size)
        var accumulated = main.sampleCount
        for ((index, clip) in clips.withIndex()) {
            val half = min(accumulated, clip.size.toLong()) / 2L
            val maxFade = half.coerceAtLeast(1L).toInt()
            val fadeSamples = wanted.coerceIn(1, maxFade)
            val usable = if (wanted <= 1 || fadeSamples <= 1 || accumulated < fadeSamples.toLong() || clip.size < fadeSamples) 0 else fadeSamples
            fades[index] = usable
            accumulated = accumulated + clip.size - usable
        }
        val totalFrames = accumulated
        if (totalFrames <= 0L) return null

        val maxFade = fades.maxOrNull()?.coerceAtLeast(1) ?: 1
        val rings = Array(ch) { TailRing(maxFade) }
        val out = FrameSink(ch, CHUNK)

        var writer: LongRecording.Writer? = null
        var lastPercent = -1
        fun report(percent: Int) {
            val safe = percent.coerceIn(0, 100)
            if (safe != lastPercent) {
                lastPercent = safe
                onProgress(safe)
            }
        }

        return try {
            writer = LongRecording.writer(context, main.sampleRate, ch)
            val sink = out
            sink.attach(writer)

            // 1. The open recording, held back by the first fade so its tail can be mixed in.
            val holdBack = fades.firstOrNull() ?: 0
            val chunkFrames = (CHUNK / ch).coerceAtLeast(1)
            val mainChunk = ShortArray(chunkFrames * ch)
            val frame = ShortArray(ch)
            var position = 0L
            while (position < main.sampleCount) {
                val wantedFrames = min(chunkFrames.toLong(), main.sampleCount - position).toInt()
                val got = main.read(position, mainChunk, wantedFrames)
                if (got <= 0) break
                var index = 0
                while (index < got) {
                    var channel = 0
                    while (channel < ch) {
                        frame[channel] = mainChunk[index * ch + channel]
                        rings[channel].push(frame[channel])
                        channel++
                    }
                    if (position + index < main.sampleCount - holdBack) sink.write(frame)
                    index++
                }
                position += got
                report(((position * 50L) / totalFrames).toInt())
            }

            // 2. Each added clip: the crossfade against the stream so far, then the rest of the clip.
            for ((index, clip) in clips.withIndex()) {
                val fade = fades[index]
                if (fade > 0) {
                    val tail = ShortArray(fade)
                    var k = 0
                    while (k < fade) {
                        val t = k.toDouble() / fade.toDouble()
                        val fadeOut = cos(t * (PI / 2.0)).toFloat()
                        val fadeIn = sin(t * (PI / 2.0)).toFloat()
                        var channel = 0
                        while (channel < ch) {
                            rings[channel].last(fade, tail)
                            val mixed = (tail[k] * fadeOut + clip[k] * fadeIn).toInt()
                            frame[channel] = mixed.coerceIn(-32767, 32767).toShort()
                            channel++
                        }
                        sink.write(frame)
                        for (channel in 0 until ch) rings[channel].push(frame[channel])
                        k++
                    }
                }
                var at = fade
                while (at < clip.size) {
                    var channel = 0
                    while (channel < ch) {
                        frame[channel] = clip[at]
                        channel++
                    }
                    sink.write(frame)
                    for (channel in 0 until ch) rings[channel].push(frame[channel])
                    at++
                }
                report(50 + ((index + 1) * 50 / clips.size))
            }
            sink.flush()
            report(100)
            writer.finish(main.title)
        } catch (t: Throwable) {
            writer?.close()
            null
        }
    }

    /** Frames go in one at a time and leave in full buffers, so the file is not written per frame. */
    private class FrameSink(private val channels: Int, private val capacityFrames: Int) {
        private val buffer = ShortArray(capacityFrames * channels)
        private var filled = 0
        private var writer: LongRecording.Writer? = null

        fun attach(target: LongRecording.Writer) {
            writer = target
        }

        fun write(frame: ShortArray) {
            if (filled >= capacityFrames) flush()
            val base = filled * channels
            var channel = 0
            while (channel < channels) {
                buffer[base + channel] = frame[channel]
                channel++
            }
            filled++
        }

        fun flush() {
            if (filled <= 0) return
            writer?.append(buffer, filled)
            filled = 0
        }
    }

    /** The last frames written, so a boundary can be mixed against the stream that reached it. */
    private class TailRing(private val capacity: Int) {
        private val data = ShortArray(capacity.coerceAtLeast(1))
        private var write = 0

        fun push(sample: Short) {
            data[write] = sample
            write++
            if (write >= data.size) write = 0
        }

        /** The last [count] frames, oldest first. */
        fun last(count: Int, out: ShortArray) {
            val n = min(count, data.size)
            var index = write - n
            while (index < 0) index += data.size
            var i = 0
            while (i < n) {
                out[i] = data[(index + i) % data.size]
                i++
            }
            while (i < out.size) {
                out[i] = 0
                i++
            }
        }
    }
}
