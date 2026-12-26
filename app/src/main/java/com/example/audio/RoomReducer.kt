package com.example.audio

import android.content.Context
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Takes a few decibels of room off the gaps between words.
 *
 * It works on the spectrum, not on the level. Every frame it asks how loud each frequency was a
 * moment ago, fades that by the room's own decay, and takes a share of it out of what is there now.
 * A fresh, louder sound is louder than its own faded past, so it is left alone; a tail is quieter
 * than the sound that made it, so it comes down. The slider decides how much of it goes.
 *
 * It is honest about its size. On a bare room it measures a few decibels off the tails with the
 * voice close to untouched; a heavily reverberant recording needs a proper recording rather than
 * this. No model, a chunk at a time, so length does not matter.
 */
object RoomReducer {

    private const val SIZE = 1024
    private const val HOP = 256
    private const val BINS = SIZE / 2 + 1

    /** The decay the estimate assumes, in seconds. A room this size is the common case. */
    private const val DECAY_SECONDS = 0.7

    /**
     * The strength the slider sets. Gentle is a light touch; strong takes more and costs more of
     * the voice, which is why the middle is the default.
     */
    fun betaFor(amount: Float): Float = 0.15f + 0.60f * amount.coerceIn(0f, 1f)

    fun floorFor(amount: Float): Float = 0.55f - 0.25f * amount.coerceIn(0f, 1f)

    /** One pass over a chunk, carrying its state so the joins do not click. */
    class State(sampleRate: Int, amount: Float = 0.5f) {
        private val rate = sampleRate.coerceIn(8000, 96000)
        private val strength = amount.coerceIn(0f, 1f)
        private val beta = betaFor(strength)
        private val floorGain = floorFor(strength)

        private val fft = Fft(SIZE / 2)
        private val spectrum = ComplexArray(BINS)
        private val window = FloatArray(SIZE) { (0.5 - 0.5 * cos(2.0 * PI * it / SIZE)).toFloat() }

        private val minDelay = max(1, (0.080 * rate / HOP).toInt())
        private val maxDelay = max(minDelay + 1, (0.250 * rate / HOP).toInt())
        private val decayPerFrame =
            10.0.pow(-3.0 * (HOP.toDouble() / rate.toDouble()) / DECAY_SECONDS).toFloat()

        private val history = Array(maxDelay) { FloatArray(BINS) }
        private var historyPos = 0
        private val previousGain = FloatArray(BINS) { 1f }

        private val pending = FloatArray(SIZE)
        private var pendingCount = 0
        private val emit = FloatArray(SIZE + HOP)
        private var emitCount = 0
        private val overlap = FloatArray(SIZE)
        private val overlapNorm = FloatArray(SIZE)
        private val frame = FloatArray(SIZE)
        private val smoothed = FloatArray(BINS)
        private val estimate = FloatArray(BINS)
        private val magnitudes = FloatArray(BINS)

        /** How many samples of silence the first frame puts in front of the real output. */
        var delaySamples: Int = SIZE
            private set

        /** Pulls the room down across the first [count] samples of [chunk], writing as it goes. */
        fun process(chunk: ShortArray, count: Int = chunk.size, out: ShortArray = chunk) {
            if (count <= 0) return
            if (strength <= 0f) {
                if (out !== chunk) System.arraycopy(chunk, 0, out, 0, count)
                return
            }
            for (i in 0 until count) {
                pending[pendingCount++] = chunk[i].toFloat()
                if (pendingCount == SIZE) {
                    frameStep()
                    shift(pending, HOP)
                    pendingCount -= HOP
                }
                out[i] = if (emitCount > 0) {
                    val value = emit[0].toInt().coerceIn(-32767, 32767)
                    shift(emit, 1)
                    emitCount--
                    value.toShort()
                } else {
                    0
                }
            }
        }

        private fun frameStep() {
            for (i in 0 until SIZE) frame[i] = pending[i] * window[i]
            fft.realForward(frame, spectrum)
            for (k in 0 until BINS) {
                val re = spectrum.re[k].toDouble()
                val im = spectrum.im[k].toDouble()
                magnitudes[k] = sqrt(re * re + im * im).toFloat()
            }
            // the loudest this frequency has been in the last 80 to 250 milliseconds, faded
            for (k in 0 until BINS) smoothed[k] = 0f
            var d = minDelay
            while (d <= maxDelay) {
                val index = ((historyPos - d) % maxDelay + maxDelay) % maxDelay
                val decay = decayPerFrame.pow(d.toFloat())
                val row = history[index]
                for (k in 0 until BINS) {
                    val candidate = row[k] * decay
                    if (candidate > smoothed[k]) smoothed[k] = candidate
                }
                d++
            }
            // a light smoothing across frequency, so the estimate is not spiky
            for (k in 0 until BINS) {
                estimate[k] = when {
                    k == 0 -> (smoothed[0] + smoothed[1]) * 0.5f
                    k == BINS - 1 -> (smoothed[BINS - 2] + smoothed[BINS - 1]) * 0.5f
                    else -> (smoothed[k - 1] + 2f * smoothed[k] + smoothed[k + 1]) * 0.25f
                }
            }
            // the gain for this frame, kept above the floor so the voice is never eaten
            for (k in 0 until BINS) {
                val m = max(magnitudes[k], 1e-9f)
                val gain = ((m - beta * estimate[k]) / m).coerceIn(floorGain, 1f)
                val blended = (previousGain[k] + 2f * gain + previousGain[k]) * 0.25f
                spectrum.re[k] = spectrum.re[k] * blended
                spectrum.im[k] = spectrum.im[k] * blended
                previousGain[k] = gain
            }
            System.arraycopy(magnitudes, 0, history[historyPos], 0, BINS)
            historyPos = (historyPos + 1) % maxDelay
            fft.realInverse(spectrum, frame)
            for (i in 0 until SIZE) {
                overlap[i] += frame[i] * window[i]
                overlapNorm[i] += window[i] * window[i]
            }
            // the first hop of the overlap is finished; queue it for output
            for (j in 0 until HOP) {
                emit[emitCount + j] = overlap[j] / max(overlapNorm[j], 1e-6f)
            }
            emitCount += HOP
            shift(overlap, HOP)
            shift(overlapNorm, HOP)
        }

        private fun shift(buffer: FloatArray, by: Int) {
            for (i in 0 until buffer.size - by) buffer[i] = buffer[i + by]
            for (i in buffer.size - by until buffer.size) buffer[i] = 0f
        }
    }

    /** How much room comes off at [amount], for a spoken preview of what will change. */
    fun describe(amount: Float): String {
        val percent = (amount.coerceIn(0f, 1f) * 100f).toInt()
        return "the room pulled down by " + percent + " percent"
    }

    /** Reduces the room across a whole array, the way the short recording tools work. */
    fun reduce(samples: ShortArray, sampleRate: Int, amount: Float = 0.5f): ShortArray {
        if (samples.isEmpty() || amount <= 0f) return samples
        val state = State(sampleRate, amount)
        val padded = ShortArray(samples.size + SIZE)
        System.arraycopy(samples, 0, padded, 0, samples.size)
        val work = ShortArray(padded.size)
        state.process(padded, padded.size, work)
        // the first frame is silence in front of the real output; take the aligned stretch
        return work.copyOfRange(SIZE, SIZE + samples.size)
    }

    /** Reduces the room across a stereo recording using separate filter state per channel. */
    fun reduceStereo(
        left: ShortArray,
        right: ShortArray,
        sampleRate: Int,
        amount: Float = 0.5f
    ): Pair<ShortArray, ShortArray> {
        if (left.isEmpty() || right.size != left.size || amount <= 0f) return left to right
        return reduce(left, sampleRate, amount) to reduce(right, sampleRate, amount)
    }

    /**
     * Reduces the room across a whole long recording, a chunk at a time, into a new work file.
     * The state is carried across the chunks so the joins are seamless. For stereo, left and
     * right each run through their own independent state so their filters never mix.
     */
    fun reduce(
        context: Context,
        source: LongRecording,
        amount: Float = 0.5f,
        onProgress: (Int) -> Unit = {}
    ): LongRecording? {
        if (source.sampleCount <= 0L) return null
        val ch = source.channels.coerceIn(1, 2)
        if (ch == 2) {
            val chunkFrames = 32768
            val inInterleaved = ShortArray(chunkFrames * 2)
            val outInterleaved = ShortArray(chunkFrames * 2)
            val inL = ShortArray(chunkFrames)
            val inR = ShortArray(chunkFrames)
            val outL = ShortArray(chunkFrames)
            val outR = ShortArray(chunkFrames)
            val slice = ShortArray(chunkFrames * 2)
            var writer: LongRecording.Writer? = null
            return try {
                writer = LongRecording.writer(context, source.sampleRate, 2)
                val stateL = State(source.sampleRate, amount)
                val stateR = State(source.sampleRate, amount)
                var skip = SIZE
                var position = 0L
                var lastPercent = -1

                fun writeFrames(count: Int) {
                    if (count <= 0) return
                    var start = 0
                    var left = count
                    if (skip > 0) {
                        val drop = min(skip, left)
                        skip -= drop
                        start += drop
                        left -= drop
                    }
                    if (left > 0) {
                        System.arraycopy(outInterleaved, start * 2, slice, 0, left * 2)
                        writer?.append(slice, left)
                    }
                }

                while (position < source.sampleCount) {
                    val wanted = min(chunkFrames.toLong(), source.sampleCount - position).toInt()
                    val got = source.read(position, inInterleaved, wanted)
                    if (got <= 0) break
                    for (i in 0 until got) {
                        inL[i] = inInterleaved[i * 2]
                        inR[i] = inInterleaved[i * 2 + 1]
                    }
                    stateL.process(inL, got, outL)
                    stateR.process(inR, got, outR)
                    for (i in 0 until got) {
                        outInterleaved[i * 2] = outL[i]
                        outInterleaved[i * 2 + 1] = outR[i]
                    }
                    writeFrames(got)
                    position += got
                    val percent = ((position * 100L) / source.sampleCount).toInt()
                    if (percent != lastPercent) {
                        lastPercent = percent
                        onProgress(percent)
                    }
                }
                java.util.Arrays.fill(inL, 0, SIZE, 0)
                java.util.Arrays.fill(inR, 0, SIZE, 0)
                stateL.process(inL, SIZE, outL)
                stateR.process(inR, SIZE, outR)
                for (i in 0 until SIZE) {
                    outInterleaved[i * 2] = outL[i]
                    outInterleaved[i * 2 + 1] = outR[i]
                }
                writeFrames(SIZE)
                writer.finish(source.title)
            } catch (_: Throwable) {
                writer?.close()
                null
            }
        }
        val buffer = ShortArray(65536)
        val produced = ShortArray(65536)
        val slice = ShortArray(65536)
        var writer: LongRecording.Writer? = null
        return try {
            writer = LongRecording.writer(context, source.sampleRate)
            val state = State(source.sampleRate, amount)
            var skip = SIZE
            var position = 0L
            var lastPercent = -1

            fun write(from: Int, count: Int) {
                if (count <= 0) return
                var start = from
                var left = count
                if (skip > 0) {
                    val drop = min(skip, left)
                    skip -= drop
                    start += drop
                    left -= drop
                }
                if (left > 0) {
                    System.arraycopy(produced, start, slice, 0, left)
                    writer?.append(slice, left)
                }
            }

            while (position < source.sampleCount) {
                val wanted = min(65536L, source.sampleCount - position).toInt()
                val got = source.read(position, buffer, wanted)
                if (got <= 0) break
                state.process(buffer, got, produced)
                write(0, got)
                position += got
                val percent = ((position * 100L) / source.sampleCount).toInt()
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
            // flush the last frame so the end of the recording is not cut off
            java.util.Arrays.fill(buffer, 0, SIZE, 0)
            state.process(buffer, SIZE, produced)
            write(0, SIZE)
            writer.finish(source.title)
        } catch (_: Throwable) {
            writer?.close()
            null
        }
    }
}
