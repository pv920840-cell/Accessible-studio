package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** One band's expander: where it starts pulling down, and how far it may pull. */
data class ExpanderBand(
    val thresholdDb: Float,
    val rangeDb: Float
)

/**
 * A five band downward expander for noise. Each band has its own threshold and its own amount,
 * and below its threshold the band is pulled down at 2 to 1, up to its amount.
 *
 * The bands are split in the FFT domain with raised-cosine edges, so the five of them always sum
 * back to the original signal when nothing is pulling down: no crossover ripple, no phase damage.
 *
 * Two switches come from GoldWave's expander. Anticipate attack looks ahead on the detector, not
 * on the audio, so a band is already down at the instant its level crosses the threshold and the
 * audio itself is never delayed. Use smoother adds a second, short smoothing stage on the gain, so
 * a small attack or release cannot make the level step.
 *
 * There is no model here and nothing decides that a sound is speech. A band is only turned down
 * when that band is quieter than its own threshold, and the whole band goes down together, so a
 * second voice is never singled out.
 *
 * Every entry point returns null instead of throwing, so the caller can fall back to the tuned
 * spectral de-noise. The length never changes.
 */
object MultiBandExpander {

    const val FFT_SIZE = 2048
    const val HOP = 512
    const val BINS = FFT_SIZE / 2 + 1
    const val BAND_COUNT = 5

    /** Band edges. Speech lives above 400 Hz and a fan lives below it, so the split sits there. */
    val EDGES_HZ = floatArrayOf(150f, 400f, 1200f, 3500f)

    const val THRESHOLD_MIN_DB = -60f
    const val THRESHOLD_MAX_DB = -12f
    const val THRESHOLD_STEP_DB = 3f
    const val RANGE_MIN_DB = 6f
    const val RANGE_MAX_DB = 24f
    const val RANGE_STEP_DB = 6f
    const val ATTACK_MS = 12f
    const val RELEASE_MS = 200f
    const val RATIO = 2f

    /** The second smoothing stage behind the Use smoother switch. */
    private const val SMOOTHER_MS = 30f

    private const val LEVEL_CAL_DB = 152.275f

    private val window = FloatArray(FFT_SIZE) { i ->
        (0.5 - 0.5 * cos(2.0 * PI * i / FFT_SIZE)).toFloat()
    }
    private const val OLA_SUM = 1.5f

    /** The band named by the noise it carries, with the range kept so the listener knows the span. */
    fun bandLabel(index: Int): String = when (index) {
        0 -> "Rumble, below 150 hertz"
        1 -> "Fan and traffic, 150 to 400 hertz"
        2 -> "Voice body, 400 to 1200 hertz"
        3 -> "Voice detail, 1200 to 3500 hertz"
        else -> "Hiss, above 3500 hertz"
    }

    fun bandShortName(index: Int): String = when (index) {
        0 -> "Rumble"
        1 -> "Fan and traffic"
        2 -> "Voice body"
        3 -> "Voice detail"
        else -> "Hiss"
    }

    /** What the band carries, said plainly, so the two voice bands warn before they are pulled. */
    fun bandHint(index: Int): String = when (index) {
        0 -> "Low rumble lives here and no voice does, so it can be pulled down hard."
        1 -> "Steady noise like a fan and traffic lives here, along with the bottom of the voice."
        2 -> "This is the body of the voice, so pull it down only when the noise is bad."
        3 -> "This carries the detail of the voice, so pulling it down thins the voice."
        else -> "This carries the top of the voice, so pulling it down thins the voice."
    }

    /** Balanced starting point: the two low bands do the work, the voice bands stay gentle. */
    fun defaultSettings(): List<ExpanderBand> = listOf(
        ExpanderBand(-30f, 18f),
        ExpanderBand(-36f, 18f),
        ExpanderBand(-45f, 12f),
        ExpanderBand(-48f, 9f),
        ExpanderBand(-50f, 9f)
    )

    /** Only the fan is pulled down: the two low bands hard, the rest left alone. */
    fun fanOnlySettings(): List<ExpanderBand> = listOf(
        ExpanderBand(-28f, 24f),
        ExpanderBand(-30f, 18f),
        ExpanderBand(-57f, 6f),
        ExpanderBand(-60f, 6f),
        ExpanderBand(-60f, 6f)
    )

    fun processOffline(
        samples: ShortArray,
        sampleRate: Int,
        bands: List<ExpanderBand> = defaultSettings(),
        anticipateAttack: Boolean = true,
        useSmoother: Boolean = true
    ): ShortArray? {
        if (samples.isEmpty()) return samples
        if (samples.size < FFT_SIZE * 2) return samples
        if (bands.size != BAND_COUNT) return null
        return try {
            val sr = sampleRate.coerceIn(8000, 96000)
            run(samples, sr, bands, anticipateAttack, useSmoother)
        } catch (t: Throwable) {
            null
        }
    }

    private fun run(
        samples: ShortArray,
        sampleRate: Int,
        bands: List<ExpanderBand>,
        anticipateAttack: Boolean,
        useSmoother: Boolean
    ): ShortArray {
        val fft = Fft(FFT_SIZE / 2)
        val weights = bandWeights(sampleRate)
        val frameSec = HOP.toDouble() / sampleRate
        // Two frames at this hop covers the whole 12 ms attack, so the gain is already where it
        // needs to be when the level arrives.
        val lookahead = if (anticipateAttack) {
            max(1, kotlin.math.ceil(ATTACK_MS / 1000.0 / frameSec).toInt())
        } else {
            0
        }
        // With anticipation the detector is measured first, one frame at a time, so the gain for a
        // frame can be taken from a frame that has not been reached yet. The audio is never held.
        val measured = if (anticipateAttack) measureLevels(samples, fft, weights) else null

        val frame = FloatArray(FFT_SIZE)
        val spec = ComplexArray(BINS)
        val kept = ComplexArray(BINS)
        val ola = FloatArray(FFT_SIZE)
        val gains = FloatArray(BAND_COUNT) { 1f }
        val smoothed = FloatArray(BAND_COUNT) { 1f }
        val perBin = FloatArray(BINS)

        val attack = (1.0 - exp(-frameSec / (ATTACK_MS / 1000.0))).toFloat()
        val release = (1.0 - exp(-frameSec / (RELEASE_MS / 1000.0))).toFloat()
        val smoother = (1.0 - exp(-frameSec / (SMOOTHER_MS / 1000.0))).toFloat()

        val out = ShortArray(samples.size)
        var start = -(FFT_SIZE - HOP)
        var outPos = 0
        var frameIndex = 0
        while (outPos < samples.size) {
            for (i in 0 until FFT_SIZE) {
                val idx = start + i
                frame[i] = if (idx in samples.indices) samples[idx] * window[i] else 0f
            }
            fft.realForward(frame, spec)

            for (b in 0 until BAND_COUNT) {
                val levelDb = if (measured != null) {
                    val row = measured[b]
                    val at = (frameIndex + lookahead).coerceAtMost(row.size - 1)
                    row[at]
                } else {
                    bandLevelDb(spec, weights[b])
                }
                val threshold = bands[b].thresholdDb
                val amount = bands[b].rangeDb
                val targetDb = if (levelDb >= threshold) {
                    0f
                } else {
                    -min(amount, (threshold - levelDb) * (RATIO - 1f))
                }
                val target = 10.0.pow((targetDb / 20.0)).toFloat()
                val coef = if (target < gains[b]) attack else release
                gains[b] += coef * (target - gains[b])
                if (useSmoother) {
                    smoothed[b] += smoother * (gains[b] - smoothed[b])
                } else {
                    smoothed[b] = gains[b]
                }
            }

            for (k in 0 until BINS) {
                var g = 0f
                for (b in 0 until BAND_COUNT) g += weights[b][k] * smoothed[b]
                perBin[k] = g
            }
            for (k in 0 until BINS) {
                kept.re[k] = spec.re[k] * perBin[k]
                kept.im[k] = spec.im[k] * perBin[k]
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
            frameIndex++
        }
        return out
    }

    /** One level per band per frame, used by Anticipate attack so the gain can look ahead. */
    private fun measureLevels(
        samples: ShortArray,
        fft: Fft,
        weights: Array<FloatArray>
    ): Array<FloatArray> {
        val frameCount = (samples.size + HOP - 1) / HOP
        val levels = Array(BAND_COUNT) { FloatArray(frameCount) }
        val frame = FloatArray(FFT_SIZE)
        val spec = ComplexArray(BINS)
        var start = -(FFT_SIZE - HOP)
        var index = 0
        while (index < frameCount) {
            for (i in 0 until FFT_SIZE) {
                val idx = start + i
                frame[i] = if (idx in samples.indices) samples[idx] * window[i] else 0f
            }
            fft.realForward(frame, spec)
            for (b in 0 until BAND_COUNT) levels[b][index] = bandLevelDb(spec, weights[b])
            start += HOP
            index++
        }
        return levels
    }

    private fun bandLevelDb(spec: ComplexArray, weights: FloatArray): Float {
        var energy = 0.0
        for (k in 0 until BINS) {
            if (weights[k] <= 0f) continue
            val re = spec.re[k]
            val im = spec.im[k]
            energy += (re * re + im * im) * weights[k]
        }
        if (energy <= 1e-12) return -120f
        return (10.0 * log10(2.0 * energy) - LEVEL_CAL_DB).toFloat()
    }

    /**
     * One weight per band per bin. Raised-cosine ramps across two bins at each edge keep the band
     * boundaries clean, and every bin's weights add to exactly one, so the bands recombine to the
     * original signal when nothing is pulling down.
     */
    private fun bandWeights(sampleRate: Int): Array<FloatArray> {
        val binHz = sampleRate.toDouble() / FFT_SIZE
        val edges = IntArray(BAND_COUNT + 1)
        edges[0] = 0
        for (i in 0 until BAND_COUNT - 1) {
            val hz = EDGES_HZ[i]
            val bin = (hz / binHz).roundToInt().coerceIn(1, BINS - 2)
            edges[i + 1] = max(edges[i] + 1, bin)
        }
        edges[BAND_COUNT] = BINS - 1

        val weights = Array(BAND_COUNT) { FloatArray(BINS) }
        for (k in 0 until BINS) {
            var b = 0
            while (b < BAND_COUNT - 1 && k >= edges[b + 1]) b++
            weights[b][k] = 1f
        }
        // Soften the two bins on either side of each internal edge.
        val ramp = 2
        for (i in 1 until BAND_COUNT) {
            val edge = edges[i]
            val lower = (edge - ramp).coerceAtLeast(0)
            val upper = (edge + ramp).coerceAtMost(BINS - 1)
            val span = (upper - lower).coerceAtLeast(1)
            for (k in lower..upper) {
                val t = (k - lower).toFloat() / span.toFloat()
                val shape = 0.5f - 0.5f * cos(PI * t).toFloat()
                weights[i - 1][k] = 1f - shape
                weights[i][k] = shape
            }
        }
        return weights
    }
}
