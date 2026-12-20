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
        val detail: String = "",
        val amounts: RepairAmounts? = null
    )

    /**
     * How much of each repair the assistant used, so the card can show it and let it be changed.
     * Zero means that repair did not run.
     */
    data class RepairAmounts(
        val plosive: Float = 0.7f,
        val mouth: Float = 0.6f,
        val crackle: Float = 0.6f,
        val clip: Float = 0.7f,
        val wind: Float = 0.7f,
        val noise: Float = 0f
    )

    // ---------------------------------------------------------------- mouth de-click

    /**
     * Mouth de-click: the small wet clicks in speech, usually 1 to 4 ms long. Each one is found
     * against a 30 ms local level, then the whole click is filled from the samples either side,
     * which is what removes it instead of turning it into a quieter click.
     */
    fun mouthDeClick(
        input: ShortArray,
        sampleRate: Int = 44100,
        strength: Float = 0.6f,
        onProgress: ((Int) -> Unit)? = null
    ): Result {
        val sr = sampleRate.coerceAtLeast(8000)
        if (input.size < sr / 20) return Result(input, 0, 0L, "Nothing to repair.")
        val window = (0.030 * sr).toInt().coerceAtLeast(32)
        // A mouth click is one to two milliseconds. Anything longer is speech: a consonant or the
        // start of a plosive. Treating those as clicks is what put crackle into a clean recording.
        val maxSpan = (0.002 * sr).toInt().coerceAtLeast(4)
        val gap = maxSpan + (0.002 * sr).toInt()
        val ratio = 5.0f - 1.0f * strength.coerceIn(0f, 1f)
        val floor = 600f - 250f * strength.coerceIn(0f, 1f)
        val out = input.copyOf()
        // The level either side of the candidate, never including the candidate itself, and the
        // louder of the two sides wins: a click sits in quiet on both sides, a burst does not.
        val before = SlidingMean(out, window)
        val after = SlidingMean(out, window)
        var count = 0
        var firstMs = 0L
        var i = window
        while (i < out.size - window) {
            if (onProgress != null && (i and 16383) == 0) onProgress(i * 100 / out.size)
            val level = maxOf(before.at((i - gap).coerceAtLeast(0)), after.at((i + gap).coerceAtMost(out.size - 1)))
            val here = abs(out[i].toInt()).toFloat()
            if (here > floor && here > level * ratio) {
                var a = i
                var b = i
                val spanLimit = (i + maxSpan).coerceAtMost(out.size - 2)
                while (b + 1 < spanLimit && abs(out[b + 1].toInt()).toFloat() > level * 1.5f) b++
                if (b - a + 1 > 3) {
                    // Three samples or more of high level is a consonant, not a click. Leave it.
                    i = b + 1
                    continue
                }
                val left = out[(a - 1).coerceAtLeast(0)].toFloat()
                val right = out[(b + 1).coerceAtMost(out.size - 1)].toFloat()
                val span = (b - a + 1).coerceAtLeast(1)
                for (k in 0 until span) {
                    val t = (k + 1).toFloat() / (span + 1)
                    out[a + k] = (left + (right - left) * t).toInt().coerceIn(-32767, 32767).toShort()
                }
                count++
                if (count == 1) firstMs = i * 1000L / sr
                before.invalidate()
                after.invalidate()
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
    fun deCrackle(
        input: ShortArray,
        sampleRate: Int = 44100,
        strength: Float = 0.6f,
        onProgress: ((Int) -> Unit)? = null
    ): Result {
        val sr = sampleRate.coerceAtLeast(8000)
        if (input.size < sr / 20) return Result(input, 0, 0L, "Nothing to repair.")
        val window = (0.010 * sr).toInt().coerceAtLeast(16)
        val maxSpan = (0.0015 * sr).toInt().coerceAtLeast(3)
        val gap = maxSpan + (0.002 * sr).toInt()
        val ratio = 5.5f - 1.0f * strength.coerceIn(0f, 1f)
        val floor = 400f - 150f * strength.coerceIn(0f, 1f)
        val out = input.copyOf()
        val before = SlidingMean(out, window)
        val after = SlidingMean(out, window)
        var count = 0
        var firstMs = 0L
        var i = 2
        while (i < out.size - 2) {
            if (onProgress != null && (i and 16383) == 0) onProgress(i * 100 / out.size)
            val level = maxOf(before.at((i - gap).coerceAtLeast(0)), after.at((i + gap).coerceAtMost(out.size - 1)))
            val here = abs(out[i].toInt()).toFloat()
            // A crackle stands alone: both of its neighbours are far below it. Inside a consonant
            // burst the neighbours are just as loud, and that is the difference.
            val leftIsLow = abs(out[i - 1].toInt()).toFloat() < here * 0.45f
            val rightIsLow = abs(out[i + 1].toInt()).toFloat() < here * 0.45f
            if (here > floor && here > level * ratio && leftIsLow && rightIsLow) {
                var b = i
                val spanLimit = (i + maxSpan).coerceAtMost(out.size - 2)
                while (b + 1 < spanLimit && abs(out[b + 1].toInt()).toFloat() > here * 0.6f) b++
                if (b - i + 1 > 2) {
                    i = b + 1
                    continue
                }
                val from = out[(i - 1).coerceAtLeast(0)].toFloat()
                val to = out[(b + 1).coerceAtMost(out.size - 1)].toFloat()
                val span = (b - i + 1).coerceAtLeast(1)
                for (k in 0 until span) {
                    val t = (k + 1).toFloat() / (span + 1)
                    out[i + k] = (from + (to - from) * t).toInt().coerceIn(-32767, 32767).toShort()
                }
                count++
                if (count == 1) firstMs = i * 1000L / sr
                before.invalidate()
                after.invalidate()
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
                while (b + 1 < out.size && out[b + 1] == out[i]) b++
                val runLength = b - i + 1
                val before = i - 1
                val after = b + 1
                // A clipped peak is flat: the converter sat at the same value for several samples.
                // Two loud samples are just a loud peak, so a run of two is not repaired, and a run
                // of equal samples that drifts is not repaired either.
                if (runLength >= 3 && before >= 0 && after < out.size) {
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
        val highRms = FloatArray(blocks)
        var state = 0f
        var lowSum = 0.0
        var highSum = 0.0
        var block = 0
        var inBlock = 0
        for (i in input.indices) {
            state += alpha * (input[i] - state)
            val high = input[i] - state
            lowSum += state.toDouble() * state
            highSum += high.toDouble() * high
            inBlock++
            if (inBlock == perBlock) {
                if (block < blocks) {
                    lowRms[block] = sqrt(lowSum / inBlock).toFloat()
                    highRms[block] = sqrt(highSum / inBlock).toFloat()
                }
                block++
                inBlock = 0
                lowSum = 0.0
                highSum = 0.0
            }
        }

        val regions = ArrayList<IntArray>()
        var runStart = -1
        for (b in 0 until blocks) {
            val low = lowRms[b]
            val high = highRms[b]
            // Wind sits below 150 hertz and carries almost nothing above it. A low male voice puts
            // its fundamental there too, but its harmonics keep the band above it busy, so the ratio
            // between the two is what separates them. Without this, Repair Assistant thinned a low
            // voice and called it wind.
            val windy = low > 220f && low > high * 1.5f
            if (windy) {
                if (runStart < 0) runStart = b
            } else if (runStart >= 0) {
                if (b - runStart >= 10) regions.add(intArrayOf(runStart, b))
                runStart = -1
            }
        }
        if (runStart >= 0 && blocks - runStart >= 10) regions.add(intArrayOf(runStart, blocks))

        // Wind is steady. Speech pulses, so a run whose level swings hard is a voice, not wind.
        val steady = ArrayList<IntArray>()
        for (r in regions) {
            var sum = 0.0
            var peak = 0f
            for (b in r[0] until r[1]) {
                sum += lowRms[b]
                if (lowRms[b] > peak) peak = lowRms[b]
            }
            val average = (sum / (r[1] - r[0])).toFloat()
            if (average > 0f && peak <= average * 2.2f) steady.add(r)
        }
        regions.clear()
        regions.addAll(steady)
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
    fun repairAssistant(
        input: ShortArray,
        sampleRate: Int = 44100,
        amounts: RepairAmounts? = null,
        onProgress: ((Int) -> Unit)? = null
    ): Result {
        val sr = sampleRate.coerceAtLeast(8000)
        val notes = ArrayList<String>()
        var pcm = input
        var firstMs = -1L

        // DC offset first: it shifts everything else.
        val mean = if (input.isEmpty()) 0.0 else input.sumOf { it.toDouble() } / input.size
        var levelSum = 0.0
        for (sample in input) levelSum += abs(sample.toInt())
        val level = if (input.isEmpty()) 0.0 else levelSum / input.size
        // A real offset is a fraction of the level, not a few counts of rounding. Twelve counts
        // fired on a plain tone and told him a repair had happened when none had.
        if (abs(mean) > maxOf(64.0, level * 0.01)) {
            val shifted = ShortArray(input.size) { (input[it] - mean).toInt().coerceIn(-32767, 32767).toShort() }
            pcm = shifted
            notes.add("DC offset removed")
        }

        // When the card has not chosen amounts, every repair runs at its own default and the
        // amounts it actually used are handed back, with zero for any repair that found nothing.
        val chosen = amounts ?: RepairAmounts()
        var usedCrackle = chosen.crackle
        var usedMouth = chosen.mouth
        var usedPlosive = chosen.plosive
        var usedWind = chosen.wind
        var usedClip = chosen.clip
        var usedNoise = chosen.noise

        onProgress?.invoke(2)
        if (usedCrackle > 0f) {
            val crackle = deCrackle(pcm, sr, usedCrackle, onProgress = { p -> onProgress?.invoke(2 + p * 23 / 100) })
            if (crackle.count > 0) {
                pcm = crackle.pcm
                notes.add(counted(crackle.count, "crackle", "crackles"))
                if (firstMs < 0) firstMs = crackle.firstMs
            } else if (amounts == null) {
                usedCrackle = 0f
            }
        }
        onProgress?.invoke(25)
        if (usedMouth > 0f) {
            val clicks = mouthDeClick(pcm, sr, usedMouth, onProgress = { p -> onProgress?.invoke(25 + p * 25 / 100) })
            if (clicks.count > 0) {
                pcm = clicks.pcm
                notes.add(counted(clicks.count, "mouth click", "mouth clicks"))
                if (firstMs < 0) firstMs = clicks.firstMs
            } else if (amounts == null) {
                usedMouth = 0f
            }
        }
        onProgress?.invoke(50)
        if (usedPlosive > 0f) {
            val plosives = StudioAudioProcessor.dePlosive(pcm, sr, usedPlosive)
            if (plosives.count > 0) {
                pcm = plosives.pcm
                notes.add(counted(plosives.count, "plosive", "plosives"))
                if (firstMs < 0) firstMs = plosives.firstMs
            } else if (amounts == null) {
                usedPlosive = 0f
            }
        }
        onProgress?.invoke(65)
        if (usedWind > 0f) {
            val wind = deWind(pcm, sr, usedWind)
            if (wind.count > 0) {
                pcm = wind.pcm
                notes.add(counted(wind.count, "wind gust", "wind gusts"))
                if (firstMs < 0) firstMs = wind.firstMs
            } else if (amounts == null) {
                usedWind = 0f
            }
        }
        onProgress?.invoke(80)
        if (usedClip > 0f) {
            val clip = deClip(pcm, sr, usedClip)
            if (clip.count > 0) {
                pcm = clip.pcm
                notes.add(counted(clip.count, "clipped run", "clipped runs"))
                if (firstMs < 0) firstMs = clip.firstMs
            } else if (amounts == null) {
                usedClip = 0f
            }
        }
        if (usedNoise > 0f) {
            val noise = speechNoiseReduction(pcm, sr, usedNoise, onProgress = { p -> onProgress?.invoke(80 + p * 18 / 100) })
            pcm = noise.pcm
            notes.add("speech noise")
        }

        onProgress?.invoke(100)
        val detail = if (notes.isEmpty()) "Nothing needed repair." else notes.joinToString(", ")
        val finalAmounts = RepairAmounts(usedPlosive, usedMouth, usedCrackle, usedClip, usedWind, usedNoise)
        return Result(pcm, notes.size, firstMs.coerceAtLeast(0L), detail, finalAmounts)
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
        strength: Float = 0.6f,
        onProgress: ((Int) -> Unit)? = null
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
            if (onProgress != null && estimated % 64 == 0) onProgress(estimated * 40 / (frameCount / 2).coerceAtLeast(1))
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
            onProgress?.invoke(40 + (blockEnd * 60 / input.size))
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

    /**
     * The average level around a sample, kept as a sliding sum. Recomputing the window for every
     * sample made the click and crackle detectors quadratic: a five minute selection took minutes.
     * This walks the window instead, so each sample costs a constant amount of work.
     */
    private class SlidingMean(private val samples: ShortArray, private val window: Int) {
        private var lo = -1
        private var hi = 0
        private var sum = 0L

        fun at(centre: Int): Float {
            val nextLo = (centre - window).coerceAtLeast(0)
            val nextHi = (centre + window).coerceAtMost(samples.size)
            if (lo < 0 || nextLo < lo || nextHi < hi) {
                lo = nextLo
                hi = nextLo
                sum = 0L
            }
            while (hi < nextHi) {
                sum += abs(samples[hi].toInt())
                hi++
            }
            while (lo < nextLo) {
                sum -= abs(samples[lo].toInt())
                lo++
            }
            val count = hi - lo
            return if (count <= 0) 0f else (sum.toDouble() / count).toFloat()
        }

        /** Call after changing samples inside the window. */
        fun invalidate() {
            lo = -1
            hi = 0
            sum = 0L
        }
    }

    private fun counted(count: Int, singular: String, plural: String): String =
        if (count == 1) "1 $singular" else "$count $plural"
}
