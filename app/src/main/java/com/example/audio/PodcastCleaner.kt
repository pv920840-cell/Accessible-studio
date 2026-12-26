package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** How hard Podcast Clean works. Light is the gentlest and Strong the most aggressive. */
enum class PodcastStrength(
    val label: String,
    val floor: Float,
    val subtraction: Float,
    val releaseMs: Float,
    val summary: String
) {
    // The gentler of the two files he approved on the computer.
    LIGHT(
        "Light", 0.30f, 0.97f, 150f,
        "The gentler setting, the one he approved. Takes the rumble and the steady hiss out and leaves the rest close to how it was."
    ),
    // The stronger of the two files he approved on the computer.
    MEDIUM(
        "Medium", 0.15f, 0.97f, 250f,
        "The stronger setting, the one he approved. Takes out more of the fan and the hiss and still keeps the voice natural."
    ),
    // One step beyond Medium.
    STRONG(
        "Strong", 0.08f, 0.98f, 250f,
        "One step beyond Medium. Takes out as much steady noise as it can, and the voice can sound a little thinner."
    )
}

/**
 * Podcast Clean: a rumble cut, a fan profile learned from the quietest parts, spectral
 * subtraction, and then a level gate.
 *
 * There is no neural model in this and nothing here decides that a sound is speech. The fan is
 * learned from the quietest half-second blocks of the recording itself, and the level gate only
 * turns the whole signal down together, so a second voice is never suppressed on purpose.
 *
 * Every entry point returns null instead of throwing, so the caller can fall back to the tuned
 * spectral de-noise and never leaves the listener with silence. The length never changes.
 */
object PodcastCleaner {

    private const val FFT_SIZE = 2048
    private const val HOP = 512
    private const val BINS = FFT_SIZE / 2 + 1
    private const val HIGH_PASS_HZ = 90.0
    private const val NOISE_BLOCK_SECONDS = 0.5
    private const val NOISE_BLOCKS = 6
    private const val TIME_SMOOTH_MS = 64.0
    private const val GATE_FRAME_MS = 5.0
    private const val GATE_PERCENTILE = 0.45
    private const val GATE_CURVE = 0.8
    private const val GATE_ATTACK_MS = 15.0

    /** Hann analysis and synthesis window, periodic, so four of them at a quarter-hop sum to 1.5. */
    private val window = FloatArray(FFT_SIZE) { i ->
        (0.5 - 0.5 * cos(2.0 * PI * i / FFT_SIZE)).toFloat()
    }
    private const val OLA_SUM = 1.5f

    fun processOffline(
        samples: ShortArray,
        sampleRate: Int,
        strength: PodcastStrength = PodcastStrength.MEDIUM,
        learnedNoise: FloatArray? = null,
        gateState: GateState? = null
    ): ShortArray? {
        if (samples.isEmpty()) return samples
        if (samples.size < FFT_SIZE * 2) return samples
        return try {
            val sr = sampleRate.coerceIn(8000, 96000)
            val hp = highPass(samples, sr)
            // A whole file is cleaned a block at a time, and learning the floor again for every
            // block would make the level step at each join. When the caller has already learned
            // it, that one floor is used for every block.
            val noise = learnedNoise ?: learnNoiseProfile(hp, sr)
            val subtracted = spectralSubtract(hp, noise, sr, strength)
            levelGate(subtracted, sr, strength, gateState)
        } catch (t: Throwable) {
            null
        }
    }

    // --------------------------------------------------------------- rumble cut

    /**
     * The noise profile this cleaner learns, handed out so the one-press chain can notch the fan's
     * own tones. One value per bin of a 2048 point transform, so a bin is the sample rate divided
     * by 2048. Null when the recording is too short to learn from.
     */
    fun learnedProfile(samples: ShortArray, sampleRate: Int): FloatArray? = try {
        val sr = sampleRate.coerceIn(8000, 96000)
        if (samples.size < FFT_SIZE * 2) {
            null
        } else {
            // The fan does not change during a recording, so the first thirty seconds is enough to
            // learn it from, and reading the whole file for a profile cost four seconds on a three
            // minute recording before the phone's own slowness was counted.
            val limit = min(samples.size, sr * 30)
            val head = if (samples.size > limit) samples.copyOfRange(0, limit) else samples
            learnNoiseProfile(highPass(head, sr), sr)
        }
    } catch (_: Throwable) {
        null
    }

    private fun highPass(samples: ShortArray, sampleRate: Int): ShortArray {
        // Two second-order sections make the fourth-order Butterworth: Q 0.5412 then 1.3066.
        val qs = doubleArrayOf(0.54119610, 1.30656296)
        var current = samples.copyOf()
        for (q in qs) {
            val c = biquadHighPass(sampleRate.toDouble(), HIGH_PASS_HZ, q)
            var x1 = 0.0
            var x2 = 0.0
            var y1 = 0.0
            var y2 = 0.0
            val next = ShortArray(current.size)
            for (i in current.indices) {
                val x0 = current[i].toDouble()
                val y0 = c[0] * x0 + c[1] * x1 + c[2] * x2 - c[3] * y1 - c[4] * y2
                x2 = x1
                x1 = x0
                y2 = y1
                y1 = y0
                next[i] = y0.roundToInt().coerceIn(-32768, 32767).toShort()
            }
            current = next
        }
        return current
    }

    /** Returns b0, b1, b2, a1, a2 already divided by a0. */
    private fun biquadHighPass(sampleRate: Double, cutoff: Double, q: Double): DoubleArray {
        val w0 = 2.0 * PI * cutoff / sampleRate
        val cw = cos(w0)
        val sw = sin(w0)
        val alpha = sw / (2.0 * q)
        val a0 = 1.0 + alpha
        val b0 = (1.0 + cw) / 2.0
        val b1 = -(1.0 + cw)
        val b2 = (1.0 + cw) / 2.0
        val a1 = -2.0 * cw
        val a2 = 1.0 - alpha
        return doubleArrayOf(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    // ------------------------------------------------------------ fan profile

    /**
     * The fan: the whole buffer split into half-second blocks, the six quietest blocks kept, and
     * the average magnitude spectrum of the windows that fall inside them.
     */
    private fun learnNoiseProfile(hp: ShortArray, sampleRate: Int): FloatArray {
        val blockLen = max(1, (sampleRate * NOISE_BLOCK_SECONDS).roundToInt())
        val blockCount = max(1, (hp.size + blockLen - 1) / blockLen)
        val energies = DoubleArray(blockCount)
        for (b in 0 until blockCount) {
            val from = b * blockLen
            val to = min(hp.size, from + blockLen)
            var sum = 0.0
            for (i in from until to) {
                val v = hp[i].toDouble()
                sum += v * v
            }
            energies[b] = if (to > from) sum / (to - from) else 0.0
        }
        // Six quiet half-seconds is the reference. A clip shorter than twelve seconds has fewer
        // blocks than that, and taking them all would learn the voice itself as noise, so keep a
        // quarter of them instead and always at least one.
        val take = min(NOISE_BLOCKS, max(1, blockCount / 4))
        val order = (0 until blockCount).sortedBy { energies[it] }
        val chosen = BooleanArray(blockCount)
        for (k in 0 until take) chosen[order[k]] = true

        val noise = FloatArray(BINS)
        var counted = 0
        forEachSpectrum(hp) { start, spec ->
            val centre = start + FFT_SIZE / 2
            val block = (centre / blockLen).coerceIn(0, blockCount - 1)
            if (centre >= 0 && chosen[block]) {
                for (k in 0 until BINS) {
                    val re = spec.re[k]
                    val im = spec.im[k]
                    noise[k] += sqrt(re * re + im * im)
                }
                counted++
            }
        }
        if (counted > 0) {
            for (k in 0 until BINS) noise[k] = noise[k] / counted.toFloat()
        }
        return noise
    }

    /** How many gate frames the threshold is learned from: about a second and a half. */
    private const val LEARN_FRAMES = 300

    /** Carried between blocks so the gate does not start again at every join. */
    class GateState {
        var threshold: Double = 0.0
        var gain: Float = 1f
    }

    /**
     * The cleaner as one continuous run.
     *
     * The overlap-add tail, the per-bin gain smoothing and the level gate all carry from frame to
     * frame, so cleaning a file a block at a time gives the same result as cleaning it in one go
     * and there is no join to hear. The overlap-add delay at the very start is filled with the
     * untouched audio, and the last few milliseconds of the file are dropped, which is inaudible.
     */
    class Continuous(
        private val strength: PodcastStrength,
        private var noise: FloatArray?
    ) : StreamingAudioFile.BlockTransform {

        private var sampleRate = 0
        private val fft = Fft(FFT_SIZE / 2)
        private val frame = FloatArray(FFT_SIZE)
        private val spec = ComplexArray(BINS)
        private val kept = ComplexArray(BINS)
        private val smooth = FloatArray(BINS) { 1f }
        private val shaped = FloatArray(BINS)
        private val ola = FloatArray(FFT_SIZE)
        private var alpha = 0f
        private val history = ShortArray(FFT_SIZE)
        private var historyFill = 0
        private var historyPos = 0
        private var newSamples = 0
        private val outRing = ShortArray(FFT_SIZE * 4)
        private var outHead = 0
        private var outTail = 0
        private var outCount = 0
        private var frameLen = 0
        private var gateFill = 0
        private var gateEnergy = 0.0
        private var gateGain = 1f
        private var gateFrom = 1f
        private var gateTo = 1f
        private var gateThreshold = 0.0
        private var gateFramesSeen = 0
        private val gateEnergies = ArrayList<Double>()

        /** One sample through the level gate, with the gain and the frame grid carried. */
        private fun gateSample(value: Short): Short {
            val x = value.toDouble()
            gateEnergy += x * x
            val t = gateFill.toFloat() / frameLen.toFloat()
            val gain = gateFrom + (gateTo - gateFrom) * t
            val out = (x * gain).roundToInt().coerceIn(-32768, 32767).toShort()
            gateFill++
            if (gateFill >= frameLen) {
                val energy = gateEnergy / frameLen
                gateFill = 0
                gateEnergy = 0.0
                if (gateFramesSeen < LEARN_FRAMES) {
                    gateEnergies.add(energy)
                    gateFramesSeen++
                    if (gateFramesSeen == LEARN_FRAMES) {
                        val sortedEnergy = gateEnergies.sorted()
                        val at = (GATE_PERCENTILE * (sortedEnergy.size - 1)).roundToInt()
                            .coerceIn(0, sortedEnergy.size - 1)
                        gateThreshold = sortedEnergy[at]
                    }
                }
                val threshold = if (gateThreshold > 0.0) gateThreshold else energy
                val ratio = if (threshold > 1e-6) energy / threshold else 1.0
                val target = ratio.pow(GATE_CURVE).toFloat().coerceIn(strength.floor, 1f)
                val frameSec = frameLen.toDouble() / sampleRate
                val attack = (1.0 - exp(-frameSec / (GATE_ATTACK_MS / 1000.0))).toFloat()
                val release = (1.0 - exp(-frameSec / (strength.releaseMs / 1000.0))).toFloat()
                val coef = if (target < gateGain) attack else release
                gateFrom = gateGain
                gateGain += coef * (target - gateGain)
                gateTo = gateGain
            }
            return out
        }

        override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
            if (count <= 0) return
            if (this.sampleRate != sampleRate) {
                this.sampleRate = sampleRate
                alpha = (1.0 - exp(-(HOP.toDouble() / sampleRate) / (TIME_SMOOTH_MS / 1000.0))).toFloat()
                frameLen = max(1, (sampleRate * GATE_FRAME_MS / 1000.0).roundToInt())
            }
            // One sample in, one sample out, so the queue only ever holds the overlap-add delay
            // and never a whole block. That is what makes a block boundary invisible.
            for (i in 0 until count) {
                val dry = buf[i]
                history[historyPos] = dry
                historyPos = (historyPos + 1) % FFT_SIZE
                if (historyFill < FFT_SIZE) historyFill++
                newSamples++
                if (newSamples == HOP) {
                    newSamples = 0
                    if (historyFill == FFT_SIZE) processFrame()
                }
                val wet = if (outCount > 0) {
                    val produced = outRing[outHead]
                    outHead = (outHead + 1) % outRing.size
                    outCount--
                    produced
                } else {
                    dry
                }
                buf[i] = gateSample(wet)
            }
        }

        private fun processFrame() {
            for (i in 0 until FFT_SIZE) {
                frame[i] = history[(historyPos + i) % FFT_SIZE] * window[i]
            }
            fft.realForward(frame, spec)
            for (k in 0 until BINS) {
                val re = spec.re[k]
                val im = spec.im[k]
                val mag = sqrt(re * re + im * im)
                val target = if (mag <= 1e-9f) {
                    strength.floor
                } else {
                    max(strength.floor, 1f - strength.subtraction * (noise?.get(k) ?: 0f) / mag)
                }
                smooth[k] += alpha * (target - smooth[k])
            }
            for (k in 0 until BINS) {
                val left = smooth[if (k > 0) k - 1 else 0]
                val right = smooth[if (k + 1 < BINS) k + 1 else BINS - 1]
                shaped[k] = 0.25f * left + 0.5f * smooth[k] + 0.25f * right
            }
            for (k in 0 until BINS) {
                kept.re[k] = spec.re[k] * shaped[k]
                kept.im[k] = spec.im[k] * shaped[k]
            }
            fft.realInverse(kept, frame)
            for (i in 0 until FFT_SIZE) ola[i] += frame[i] * window[i]
            for (i in 0 until HOP) {
                outRing[outTail] = (ola[i] / OLA_SUM).roundToInt().coerceIn(-32768, 32767).toShort()
                outTail = (outTail + 1) % outRing.size
                outCount++
            }
            for (i in 0 until FFT_SIZE - HOP) ola[i] = ola[i + HOP]
            for (i in FFT_SIZE - HOP until FFT_SIZE) ola[i] = 0f
        }
    }

    private fun forEachSpectrum(hp: ShortArray, body: (Int, ComplexArray) -> Unit) {
        val fft = Fft(FFT_SIZE / 2)
        val frame = FloatArray(FFT_SIZE)
        val spec = ComplexArray(BINS)
        var start = -(FFT_SIZE - HOP)
        var pos = 0
        while (pos < hp.size) {
            fillWindowed(hp, start, frame)
            fft.realForward(frame, spec)
            body(start, spec)
            start += HOP
            pos += HOP
        }
    }

    private fun fillWindowed(source: ShortArray, start: Int, out: FloatArray) {
        for (i in 0 until FFT_SIZE) {
            val idx = start + i
            out[i] = if (idx in source.indices) source[idx] * window[i] else 0f
        }
    }

    // ------------------------------------------------------ spectral subtraction

    private fun spectralSubtract(
        hp: ShortArray,
        noise: FloatArray,
        sampleRate: Int,
        strength: PodcastStrength
    ): ShortArray {
        val fft = Fft(FFT_SIZE / 2)
        val frame = FloatArray(FFT_SIZE)
        val spec = ComplexArray(BINS)
        val kept = ComplexArray(BINS)
        val ola = FloatArray(FFT_SIZE)
        val smooth = FloatArray(BINS) { 1f }
        val shaped = FloatArray(BINS)
        val alpha = (1.0 - exp(-(HOP.toDouble() / sampleRate) / (TIME_SMOOTH_MS / 1000.0))).toFloat()
        val out = ShortArray(hp.size)
        var start = -(FFT_SIZE - HOP)
        var outPos = 0
        while (outPos < hp.size) {
            fillWindowed(hp, start, frame)
            fft.realForward(frame, spec)
            for (k in 0 until BINS) {
                val re = spec.re[k]
                val im = spec.im[k]
                val mag = sqrt(re * re + im * im)
                val target = if (mag <= 1e-9f) {
                    strength.floor
                } else {
                    max(strength.floor, 1f - strength.subtraction * noise[k] / mag)
                }
                smooth[k] += alpha * (target - smooth[k])
            }
            // Frequency smoothing across three bins keeps single-bin holes from sounding hollow.
            for (k in 0 until BINS) {
                val left = smooth[if (k > 0) k - 1 else 0]
                val right = smooth[if (k + 1 < BINS) k + 1 else BINS - 1]
                shaped[k] = 0.25f * left + 0.5f * smooth[k] + 0.25f * right
            }
            // Original phase is kept: only the magnitude is scaled.
            for (k in 0 until BINS) {
                kept.re[k] = spec.re[k] * shaped[k]
                kept.im[k] = spec.im[k] * shaped[k]
            }
            fft.realInverse(kept, frame)
            for (i in 0 until FFT_SIZE) ola[i] += frame[i] * window[i]
            for (i in 0 until HOP) {
                val p = outPos + i
                if (p < out.size) out[p] = (ola[i] / OLA_SUM).roundToInt().coerceIn(-32768, 32767).toShort()
            }
            for (i in 0 until FFT_SIZE - HOP) ola[i] = ola[i + HOP]
            for (i in FFT_SIZE - HOP until FFT_SIZE) ola[i] = 0f
            start += HOP
            outPos += HOP
        }
        return out
    }

    // --------------------------------------------------------------- level gate

    /**
     * The level gate. Five millisecond frames, the threshold at the 45th percentile of frame
     * energy, a gain curve, and then one-pole smoothing with a fast attack and a slow release.
     * The slow release is what stops a voice fading in and out between words.
     */
    private fun levelGate(
        input: ShortArray,
        sampleRate: Int,
        strength: PodcastStrength,
        state: GateState? = null
    ): ShortArray {
        val frameLen = max(1, (sampleRate * GATE_FRAME_MS / 1000.0).roundToInt())
        val frames = input.size / frameLen
        if (frames < 4) return input
        val energy = DoubleArray(frames)
        for (f in 0 until frames) {
            val from = f * frameLen
            var sum = 0.0
            for (i in from until from + frameLen) {
                val v = input[i].toDouble()
                sum += v * v
            }
            energy[f] = sum / frameLen
        }
        val sorted = energy.sorted()
        val at = (GATE_PERCENTILE * (sorted.size - 1)).roundToInt().coerceIn(0, sorted.size - 1)
        val learned = if (state != null && state.threshold > 0.0) state.threshold else sorted[at]
        if (state != null) state.threshold = learned
        val threshold = learned
        if (threshold <= 1e-6) return input

        val gains = FloatArray(frames)
        var g = state?.gain ?: 1f
        val frameSec = frameLen.toDouble() / sampleRate
        val attack = (1.0 - exp(-frameSec / (GATE_ATTACK_MS / 1000.0))).toFloat()
        val release = (1.0 - exp(-frameSec / (strength.releaseMs / 1000.0))).toFloat()
        for (f in 0 until frames) {
            val ratio = energy[f] / threshold
            val target = ratio.pow(GATE_CURVE).toFloat().coerceIn(strength.floor, 1f)
            val coef = if (target < g) attack else release
            g += coef * (target - g)
            gains[f] = g
        }

        if (state != null) state.gain = gains[frames - 1]
        val out = ShortArray(input.size)
        for (f in 0 until frames) {
            val from = f * frameLen
            val g0 = gains[f]
            val g1 = if (f + 1 < frames) gains[f + 1] else g0
            for (i in 0 until frameLen) {
                val t = i.toFloat() / frameLen.toFloat()
                val gg = g0 + (g1 - g0) * t
                out[from + i] = (input[from + i] * gg).roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
        val tailFrom = frames * frameLen
        for (i in tailFrom until input.size) out[i] = input[i]
        return out
    }
}
