package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The repairs that need no model: mouth de-click, de-crackle, de-clip, de-wind, the Repair
 * Assistant that runs them in a fixed order, and the speech noise reduction that learns its own
 * noise profile.
 *
 * Every function returns its result with a count and the position of the first thing it repaired,
 * so the screen can say what happened to someone who cannot see the waveform.
 */
object ModelFreeRepairs {

    data class Result(
        val pcm: ShortArray,
        val count: Int,
        val firstMs: Long,
        val detail: String = ""
    )

    // ---------------------------------------------------------------- mouth de-click

    /**
     * Mouth de-click: the small wet clicks in speech, usually 1 to 4 ms long. Each one is found
     * against a 30 ms local level, then the whole click is filled from the samples either side,
     * which is what removes it instead of turning it into a quieter click.
     */
    fun mouthDeClick(input: ShortArray, sampleRate: Int = 44100, strength: Float = 0.6f): Result {
        val sr = sampleRate.coerceAtLeast(8000)
        if (input.size < sr / 20) return Result(input, 0, 0L, "Nothing to repair.")
        val window = (0.030 * sr).toInt().coerceAtLeast(32)
        val maxSpan = (0.005 * sr).toInt().coerceAtLeast(8)
        val ratio = 4.0f - 1.5f * strength.coerceIn(0f, 1f)
        val floor = 600f - 250f * strength.coerceIn(0f, 1f)
        val out = input.copyOf()
        var count = 0
        var firstMs = 0L
        var i = window
        while (i < out.size - window) {
            val level = localMeanAbs(out, i, window)
            val here = abs(out[i].toInt()).toFloat()
            if (here > floor && here > level * ratio) {
                var a = i
                var b = i
                val spanLimit = (i + maxSpan).coerceAtMost(out.size - 2)
                while (b + 1 < spanLimit && abs(out[b + 1].toInt()).toFloat() > level * 1.5f) b++
                val left = out[(a - 1).coerceAtLeast(0)].toFloat()
                val right = out[(b + 1).coerceAtMost(out.size - 1)].toFloat()
                val span = (b - a + 1).coerceAtLeast(1)
                for (k in 0 until span) {
                    val t = (k + 1).toFloat() / (span + 1)
                    out[a + k] = (left + (right - left) * t).toInt().coerceIn(-32767, 32767).toShort()
                }
                count++
                if (count == 1) firstMs = i * 1000L / sr
                i = b + window
            } else {
                i++
            }
        }
        return Result(out, count, firstMs, "")
    }

    // ---------------------------------------------------------------- de-crackle

    /**
     * De-crackle: dense, tiny impulses, the sound of old vinyl or a bad cable. It looks in a 10 ms
     * window with a lower threshold than the mouth de-click and fills only the few samples that
     * are out of place, so consonants survive.
     */
    fun deCrackle(input: ShortArray, sampleRate: Int = 44100, strength: Float = 0.6f): Result {
        val sr = sampleRate.coerceAtLeast(8000)
        if (input.size < sr / 20) return Result(input, 0, 0L, "Nothing to repair.")
        val window = (0.010 * sr).toInt().coerceAtLeast(16)
        val maxSpan = (0.002 * sr).toInt().coerceAtLeast(4)
        val ratio = 3.0f - 0.8f * strength.coerceIn(0f, 1f)
        val floor = 400f - 150f * strength.coerceIn(0f, 1f)
        val out = input.copyOf()
        var count = 0
        var firstMs = 0L
        var i = 2
        while (i < out.size - 2) {
            val level = localMeanAbs(out, i, window)
            val here = abs(out[i].toInt()).toFloat()
            val leftIsLow = abs(out[i - 1].toInt()).toFloat() < here * 0.7f
            val rightIsLow = abs(out[i + 1].toInt()).toFloat() < here * 0.7f
            if (here > floor && here > level * ratio && (leftIsLow || rightIsLow)) {
                var b = i
                val spanLimit = (i + maxSpan).coerceAtMost(out.size - 2)
                while (b + 1 < spanLimit && abs(out[b + 1].toInt()).toFloat() > here * 0.6f) b++
                val from = out[(i - 1).coerceAtLeast(0)].toFloat()
                val to = out[(b + 1).coerceAtMost(out.size - 1)].toFloat()
                val span = (b - i + 1).coerceAtLeast(1)
                for (k in 0 until span) {
                    val t = (k + 1).toFloat() / (span + 1)
                    out[i + k] = (from + (to - from) * t).toInt().coerceIn(-32767, 32767).toShort()
                }
                count++
                if (count == 1) firstMs = i * 1000L / sr
                i = b + 3
            } else {
                i++
            }
        }
        return Result(out, count, firstMs, "")
    }

    // ---------------------------------------------------------------- de-clip

    /**
     * De-clip: finds flat-topped runs at the ceiling and rebuilds the peak between the last clean
     * sample before the run and the first clean sample after it. Mild clipping is rebuilt well;
     * heavy clipping cannot be, and the card says so.
     */
    fun deClip(input: ShortArray, sampleRate: Int = 44100, strength: Float = 0.7f): Result {
        val sr = sampleRate.coerceAtLeast(8000)
        if (input.size < 64) return Result(input, 0, 0L, "Nothing to repair.")
        val ceiling = (32767f * (0.995f - 0.03f * strength.coerceIn(0f, 1f))).toInt()
        val out = input.copyOf()
        var count = 0
        var firstMs = 0L
        var i = 0
        while (i < out.size) {
            if (abs(out[i].toInt()) >= ceiling) {
                var b = i
                while (b + 1 < out.size && abs(out[b + 1].toInt()) >= ceiling) b++
                val runLength = b - i + 1
                val before = i - 1
                val after = b + 1
                if (runLength >= 2 && before >= 0 && after < out.size) {
                    val sign = if (out[i].toInt() >= 0) 1f else -1f
                    val left = out[before].toFloat()
                    val right = out[after].toFloat()
                    // Raised cosine from the clean sample before to the clean sample after, lifted
                    // towards the ceiling by the amount the run was clipped, which is what puts the
                    // rounded top back.
                    for (k in 0 until runLength) {
                        val t = (k + 1).toFloat() / (runLength + 1)
                        val bridge = left + (right - left) * t
                        val lift = sign * (ceiling * 0.02f * strength.coerceIn(0f, 1f)) *
                            kotlin.math.sin(PI * t).toFloat()
                        out[i + k] = (bridge + lift).toInt().coerceIn(-32767, 32767).toShort()
                    }
                    count++
                    if (count == 1) firstMs = i * 1000L / sr
                }
                i = b + 1
            } else {
                i++
            }
        }
        return Result(out, count, firstMs, "")
    }

    // ---------------------------------------------------------------- de-wind

    /**
     * De-wind: wind and handling noise are low frequency and broadband, and they last far longer
     * than a plosive. Where the band below 150 Hz carries most of the energy for at least 100 ms,
     * that band is ducked, with 30 ms ramps so the joins are inaudible.
     */
    fun deWind(input: ShortArray, sampleRate: Int = 44100, strength: Float = 0.7f): Result {
        val sr = sampleRate.coerceAtLeast(8000)
        if (input.size < sr / 5) return Result(input, 0, 0L, "Nothing to repair.")
        val alpha = (1f - exp(-2.0 * PI * 150.0 / sr)).toFloat()
        val blockMs = 10
        val perBlock = (sr * blockMs / 1000).coerceAtLeast(1)
        val blocks = input.size / perBlock
        if (blocks < 4) return Result(input, 0, 0L, "Nothing to repair.")
        val lowRms = FloatArray(blocks)
        val fullRms = FloatArray(blocks)
        var state = 0f
        var lowSum = 0.0
        var fullSum = 0.0
        var block = 0
        var inBlock = 0
        for (i in input.indices) {
            state += alpha * (input[i] - state)
            lowSum += state.toDouble() * state
            fullSum += input[i].toDouble() * input[i]
            inBlock++
            if (inBlock == perBlock) {
                if (block < blocks) {
                    lowRms[block] = sqrt(lowSum / inBlock).toFloat()
                    fullRms[block] = sqrt(fullSum / inBlock).toFloat()
                }
                block++
                inBlock = 0
                lowSum = 0.0
                fullSum = 0.0
            }
        }

        val regions = ArrayList<IntArray>()
        var runStart = -1
        for (b in 0 until blocks) {
            val low = lowRms[b]
            val full = fullRms[b]
            val windy = low > 220f && low > full * 0.55f
            if (windy) {
                if (runStart < 0) runStart = b
            } else if (runStart >= 0) {
                if (b - runStart >= 10) regions.add(intArrayOf(runStart, b))
                runStart = -1
            }
        }
        if (runStart >= 0 && blocks - runStart >= 10) regions.add(intArrayOf(runStart, blocks))
        if (regions.isEmpty()) return Result(input, 0, 0L, "")

        val duck = strength.coerceIn(0f, 1f)
        val out = ShortArray(input.size)
        val gain = FloatArray(blocks) { 1f }
        val rampBlocks = 3
        for (r in regions) {
            val from = (r[0] - rampBlocks).coerceAtLeast(0)
            val to = (r[1] + rampBlocks).coerceAtMost(blocks)
            for (b in from until to) {
                val g = when {
                    b < r[0] -> 1f - duck * ((b - from).toFloat() / rampBlocks)
                    b >= r[1] -> 1f - duck * ((to - b).toFloat() / rampBlocks)
                    else -> 1f - duck
                }
                if (g < gain[b]) gain[b] = g
            }
        }

        state = 0f
        for (i in input.indices) {
            state += alpha * (input[i] - state)
            val b = (i / perBlock).coerceIn(0, blocks - 1)
            val g = gain[b]
            val value = input[i] - state * (1f - g)
            out[i] = value.toInt().coerceIn(-32767, 32767).toShort()
        }
        return Result(out, regions.size, regions.first()[0].toLong() * blockMs, "")
    }

    // ---------------------------------------------------------------- repair assistant

    /**
     * Repair Assistant: no decisions to make. It measures by running the repairs in the order that
     * matters (crackle, clicks, plosives, wind, clipping) and only keeps a step that found
     * something, so a clean recording comes back untouched.
     */
    fun repairAssistant(input: ShortArray, sampleRate: Int = 44100): Result {
        val sr = sampleRate.coerceAtLeast(8000)
        val notes = ArrayList<String>()
        var pcm = input
        var firstMs = -1L

        // DC offset first: it shifts everything else.
        val mean = if (input.isEmpty()) 0.0 else input.sumOf { it.toDouble() } / input.size
        if (abs(mean) > 12.0) {
            val shifted = ShortArray(input.size) { (input[it] - mean).toInt().coerceIn(-32767, 32767).toShort() }
            pcm = shifted
            notes.add("DC offset removed")
        }

        val crackle = deCrackle(pcm, sr)
        if (crackle.count > 0) {
            pcm = crackle.pcm
            notes.add("${crackle.count} crackles")
            if (firstMs < 0) firstMs = crackle.firstMs
        }
        val clicks = mouthDeClick(pcm, sr)
        if (clicks.count > 0) {
            pcm = clicks.pcm
            notes.add("${clicks.count} mouth clicks")
            if (firstMs < 0) firstMs = clicks.firstMs
        }
        val plosives = StudioAudioProcessor.dePlosive(pcm, sr, 0.7f)
        if (plosives.count > 0) {
            pcm = plosives.pcm
            notes.add("${plosives.count} plosives")
            if (firstMs < 0) firstMs = plosives.firstMs
        }
        val wind = deWind(pcm, sr)
        if (wind.count > 0) {
            pcm = wind.pcm
            notes.add("${wind.count} wind gusts")
            if (firstMs < 0) firstMs = wind.firstMs
        }
        val clip = deClip(pcm, sr)
        if (clip.count > 0) {
            pcm = clip.pcm
            notes.add("${clip.count} clipped runs")
            if (firstMs < 0) firstMs = clip.firstMs
        }

        val detail = if (notes.isEmpty()) "Nothing needed repair." else notes.joinToString(", ")
        return Result(pcm, notes.size, firstMs.coerceAtLeast(0L), detail)
    }

    // ---------------------------------------------------------------- speech noise reduction

    /**
     * Speech noise reduction: learns the noise per band from the quietest 1.5 seconds anywhere in
     * the selection, then suppresses each band by its own amount with a floor that keeps the low
     * end of a voice intact. Gains are smoothed across frames so the result does not have the
     * watery, bubbling artefact plain spectral subtraction leaves.
     */
    fun speechNoiseReduction(
        input: ShortArray,
        sampleRate: Int = 44100,
        strength: Float = 0.6f
    ): Result {
        val sr = sampleRate.coerceAtLeast(8000)
        val n = 1024
        val hop = 256
        val half = n / 2
        val bins = half + 1
        if (input.size < n * 2) return Result(input, 0, 0L, "The selection is too short to learn its noise.")
        val fft = Fft(half)
        val spectrum = ComplexArray(bins)
        val frame = FloatArray(n)
        val window = FloatArray(n) { (0.5 - 0.5 * cos(2.0 * PI * it / (n - 1))).toFloat() }
        val frameCount = (input.size - n) / hop + 1
        val blockFrames = ((1.5 * sr) / hop).toInt().coerceAtLeast(4)

        // Pass one: the noise floor per band, from a decaying minimum across the whole selection.
        val noise = FloatArray(bins) { 1e-6f }
        val blockMin = FloatArray(bins) { Float.MAX_VALUE }
        var blocksSeen = 0
        // The quietest frame in a block is far below the average noise power in that band: for a
        // noise floor the minimum of M looks is about 1/M of the mean, so the minimum is scaled back
        // up by that factor before it is used as the floor for the band.
        val biasFactor = blockFrames.toFloat() * 0.7f
        var estimated = 0
        var f = 0
        while (f < frameCount) {
            fillFrame(input, f * hop, frame, window)
            fft.realForward(frame, spectrum)
            for (b in 0 until bins) {
                val power = spectrum.re[b] * spectrum.re[b] + spectrum.im[b] * spectrum.im[b]
                if (power < blockMin[b]) blockMin[b] = power
            }
            estimated++
            if (estimated % blockFrames == 0 || f + 2 >= frameCount) {
                for (b in 0 until bins) {
                    val minPower = if (blockMin[b] == Float.MAX_VALUE) 1e-6f else blockMin[b] * biasFactor
                    noise[b] = if (blocksSeen < 8) {
                        (noise[b] * blocksSeen + minPower) / (blocksSeen + 1)
                    } else {
                        0.8f * noise[b] + 0.2f * minPower
                    }
                    blockMin[b] = Float.MAX_VALUE
                }
                blocksSeen++
            }
            f += 2
        }

        val overSubtract = 1.2f + 1.6f * strength.coerceIn(0f, 1f)
        val floorFor = FloatArray(bins) { b ->
            val hz = b.toFloat() * sr / n
            when {
                hz < 300f -> 0.30f - 0.15f * strength.coerceIn(0f, 1f)
                hz < 2000f -> 0.12f - 0.07f * strength.coerceIn(0f, 1f)
                else -> 0.06f - 0.04f * strength.coerceIn(0f, 1f)
            }
        }

        // Pass two, in blocks, so a long file never holds more than a block in memory.
        val out = ShortArray(input.size)
        val blockSize = (20 * sr / hop) * hop
        val previousGain = FloatArray(bins) { 1f }
        var suppressed = 0.0
        var suppressedFrames = 0
        var blockStart = 0
        while (blockStart < input.size) {
            val blockEnd = min(blockStart + blockSize, input.size)
            val accLength = (blockEnd - blockStart) + n
            val acc = FloatArray(accLength)
            val weight = FloatArray(accLength)
            var frameIndex = blockStart / hop
            while (frameIndex * hop + n <= blockEnd) {
                fillFrame(input, frameIndex * hop, frame, window)
                fft.realForward(frame, spectrum)
                for (b in 0 until bins) {
                    val power = spectrum.re[b] * spectrum.re[b] + spectrum.im[b] * spectrum.im[b]
                    val noisePower = noise[b] * overSubtract
                    val raw = if (power <= 1e-9f) floorFor[b] else (power - noisePower) / power
                    var gain = raw.coerceIn(floorFor[b], 1f)
                    // Fast down, slow up: this is what keeps the noise from bubbling.
                    val smoothed = if (gain < previousGain[b]) 0.65f * gain + 0.35f * previousGain[b]
                    else 0.30f * gain + 0.70f * previousGain[b]
                    previousGain[b] = smoothed
                    spectrum.re[b] *= smoothed
                    spectrum.im[b] *= smoothed
                    if (frameIndex % 8 == 0) {
                        suppressed += -20.0 * log10(smoothed.toDouble().coerceAtLeast(0.001))
                        suppressedFrames++
                    }
                }
                fft.realInverse(spectrum, frame)
                val offset = frameIndex * hop - blockStart
                for (k in 0 until n) {
                    val index = offset + k
                    if (index in 0 until accLength) {
                        acc[index] += frame[k] * window[k]
                        weight[index] += window[k] * window[k]
                    }
                }
                frameIndex++
            }
            for (k in 0 until (blockEnd - blockStart)) {
                val w = weight[k]
                val value = if (w > 1e-6f) acc[k] / w else 0f
                out[blockStart + k] = value.toInt().coerceIn(-32767, 32767).toShort()
            }
            blockStart = blockEnd
        }

        var noisePower = noise[0].toDouble()
        for (b in 1 until bins) {
            noisePower += if (b == bins - 1) noise[b].toDouble() else 2.0 * noise[b]
        }
        val noiseRms = sqrt(noisePower.coerceAtLeast(0.0)) / n
        val noiseDb = 20.0 * log10((noiseRms / 32768.0).coerceAtLeast(1e-6))
        val averageSuppression = if (suppressedFrames == 0) 0 else (suppressed / suppressedFrames).roundToInt()
        val detail = "Noise floor about ${noiseDb.roundToInt()} decibels. " +
            "Up to about $averageSuppression decibels of noise removed."
        return Result(out, suppressedFrames, 0L, detail)
    }

    private fun fillFrame(input: ShortArray, start: Int, frame: FloatArray, window: FloatArray) {
        for (k in frame.indices) {
            val index = start + k
            frame[k] = if (index in input.indices) input[index].toFloat() * window[k] else 0f
        }
    }

    private fun localMeanAbs(samples: ShortArray, centre: Int, window: Int): Float {
        val from = (centre - window).coerceAtLeast(0)
        val to = (centre + window).coerceAtMost(samples.size)
        if (to <= from) return 0f
        var sum = 0.0
        for (i in from until to) sum += abs(samples[i].toInt())
        return (sum / (to - from)).toFloat()
    }
}
