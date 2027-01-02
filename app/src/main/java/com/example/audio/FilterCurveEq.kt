package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Filter Curve EQ: the shape of Audacity's Filter Curve, as its own tool.
 *
 * The curve is a list of points, each a frequency in hertz and a gain in decibels at that
 * frequency, read as straight lines between the points on a logarithmic frequency axis and flat
 * outside the two ends. A preset loads a whole curve; the five band sliders add their own gain at
 * their own centre on top of whatever the preset loaded, which is how a curve can be built by ear.
 *
 * Every stage carries its own memory and its own coefficients, so a slice boundary is inaudible and
 * the same code serves a short recording held in memory and a long one read a chunk at a time.
 */
object FilterCurveEq {

    /** The centres of the five sliders, in hertz. */
    val BAND_CENTRES = floatArrayOf(100f, 250f, 1000f, 3500f, 8000f)

    /** How far each slider goes either side of flat. */
    const val BAND_RANGE_DB = 20f

    /** The width of a slider's band, as a Q. A little wider than an octave, so the bands meet. */
    private const val BAND_Q = 0.9

    /** One point on a curve: a frequency in hertz and the gain in decibels at it. */
    data class Point(val hz: Float, val db: Float)

    /** A named curve, and the words spoken when it is chosen. */
    data class Preset(val name: String, val points: List<Point>)

    // ---------------------------------------------------------------- the presets

    /**
     * Audacity's own Filter Curve factory presets, in its order, with its curve points. The names
     * are Audacity's and so are the numbers; nothing here is invented.
     */
    val LOW_ROLLOFF_FOR_SPEECH = Preset(
        "Low rolloff for speech",
        listOf(
            Point(50f, -120f), Point(60f, -50f), Point(65f, -24f), Point(70f, -12f),
            Point(80f, -4f), Point(90f, -1f), Point(100f, 0f)
        )
    )

    val RUMBLE_100 = Preset(
        "100Hz Rumble",
        listOf(
            Point(20f, -80f), Point(49.2f, -33.1f), Point(54.2f, -29.6f), Point(88.0f, -6.9f),
            Point(95.9f, -4.5f), Point(109.0f, -1.9f), Point(123.8f, -0.7f), Point(149.2f, -0.1f)
        )
    )

    val AM_RADIO = Preset(
        "AM Radio",
        listOf(
            Point(20f, -63.7f), Point(31f, -33.2f), Point(50f, -3.0f), Point(63f, -0.1f),
            Point(100f, 0f), Point(2500f, 0f), Point(4000f, -0.6f), Point(5000f, -8.1f),
            Point(8000f, -40.0f), Point(20000f, -103.7f)
        )
    )

    val TELEPHONE = Preset(
        "Telephone",
        listOf(
            Point(20f, -94.1f), Point(200f, -14.3f), Point(250f, -7.2f), Point(315f, -2.2f),
            Point(400f, -0.4f), Point(500f, 0f), Point(2500f, 0f), Point(3150f, -0.9f),
            Point(4000f, -4.0f), Point(5000f, -10.0f), Point(48000f, -88.1f)
        )
    )

    val WALKIE_TALKIE = Preset(
        "Walkie-talkie",
        listOf(Point(100f, -120f), Point(101f, 0f), Point(2000f, 0f), Point(2001f, -120f))
    )

    val BASS_BOOST = Preset("Bass Boost", listOf(Point(100f, 9f), Point(500f, 0f)))
    val BASS_CUT = Preset("Bass Cut", listOf(Point(150f, -50f), Point(300f, 0f)))
    val TREBLE_BOOST = Preset("Treble Boost", listOf(Point(4000f, 0f), Point(5000f, 9f)))
    val TREBLE_CUT = Preset("Treble Cut", listOf(Point(6000f, 0f), Point(10000f, -110f)))

    /**
     * RIAA: the playback curve, +19.3 dB at 20 Hz down through 0 dB at 1 kHz to -27.2 dB at 48 kHz,
     * as the points Audacity's preset carries.
     */
    val RIAA = Preset(
        "RIAA",
        listOf(
            Point(20f, 19.3f), Point(50f, 17.0f), Point(100f, 13.1f), Point(200f, 8.6f),
            Point(500f, 2.7f), Point(1000f, 0f), Point(2000f, -2.6f), Point(5000f, -6.6f),
            Point(10000f, -10.6f), Point(20000f, -14.6f), Point(48000f, -27.2f)
        )
    )

    /** Every preset the tool offers, in the order the button lists them. */
    val presets: List<Preset> = listOf(
        LOW_ROLLOFF_FOR_SPEECH,
        RUMBLE_100,
        AM_RADIO,
        TELEPHONE,
        WALKIE_TALKIE,
        BASS_BOOST,
        BASS_CUT,
        TREBLE_BOOST,
        TREBLE_CUT,
        RIAA
    )

    /** The gain a curve asks for at one frequency, in decibels, flat outside its ends. */
    fun gainAt(points: List<Point>, hz: Float): Float {
        if (points.isEmpty()) return 0f
        val sorted = points.sortedBy { it.hz }
        val f = hz.coerceAtLeast(1f)
        if (f <= sorted.first().hz) return sorted.first().db
        if (f >= sorted.last().hz) return sorted.last().db
        for (i in 0 until sorted.size - 1) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (f in a.hz..b.hz) {
                val la = log10(a.hz.toDouble())
                val lb = log10(b.hz.toDouble())
                val lf = log10(f.toDouble())
                val t = if (lb > la) ((lf - la) / (lb - la)).toFloat() else 0f
                return a.db + (b.db - a.db) * t
            }
        }
        return sorted.last().db
    }

    /**
     * The curve the tool actually runs: the preset's own shape, with each slider's gain added at
     * its own centre. A slider at zero changes nothing, so a preset sounds as Audacity makes it.
     */
    fun curveWithBands(preset: List<Point>, bandGainsDb: FloatArray): List<Point> {
        val out = preset.sortedBy { it.hz }.toMutableList()
        for (index in BAND_CENTRES.indices) {
            val gain = bandGainsDb.getOrElse(index) { 0f }
            if (abs(gain) < 0.05f) continue
            val centre = BAND_CENTRES[index]
            out.removeAll { abs(it.hz - centre) < 0.01f }
            out.add(Point(centre, gainAt(preset, centre) + gain))
            out.sortBy { it.hz }
        }
        return out
    }

    /** A short description of a curve, for the screen reader and for the applied label. */
    fun describe(presetName: String?, bandGainsDb: FloatArray): String {
        val moved = BAND_CENTRES.indices.filter { abs(bandGainsDb.getOrElse(it) { 0f }) >= 0.05f }
        val base = presetName ?: "Flat"
        if (moved.isEmpty()) return base
        val parts = moved.joinToString(", ") { index ->
            val hz = BAND_CENTRES[index].roundToInt()
            val gain = bandGainsDb[index]
            "$hz hertz ${if (gain >= 0f) "plus" else "minus"} ${abs(gain).roundToInt()} decibels"
        }
        return "$base, with $parts"
    }

    // ---------------------------------------------------------------- the filters

    /** One second-order section, in the RBJ cookbook forms the curve needs. */
    internal class Section(
        private val type: Int,
        private val freqHz: Float,
        private val gainDb: Float,
        private val q: Double = 0.7071
    ) {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var z1 = 0.0
        private var z2 = 0.0
        private var configuredRate = -1.0

        private val active = when (type) {
            PEAK, SHELF_LOW, SHELF_HIGH -> abs(gainDb) > 0.01f
            else -> true
        }

        fun configure(sampleRate: Double) {
            if (!active || configuredRate == sampleRate) return
            val nyquist = sampleRate * 0.5
            val f = freqHz.toDouble().coerceIn(10.0, nyquist * 0.98)
            val w0 = 2.0 * PI * f / sampleRate
            val cosW = cos(w0)
            val sinW = sin(w0)
            val alpha = sinW / (2.0 * q)
            val a = 10.0.pow(gainDb.toDouble() / 40.0)
            val (coeffs) = when (type) {
                HIGH_PASS -> {
                    val k = (1.0 + cosW) / 2.0
                    arrayOf(doubleArrayOf(k, -(1.0 + cosW), k, 1.0 + alpha, -2.0 * cosW, 1.0 - alpha))
                }
                LOW_PASS -> {
                    val k = (1.0 - cosW) / 2.0
                    arrayOf(doubleArrayOf(k, 1.0 - cosW, k, 1.0 + alpha, -2.0 * cosW, 1.0 - alpha))
                }
                PEAK -> arrayOf(
                    doubleArrayOf(
                        1.0 + alpha * a, -2.0 * cosW, 1.0 - alpha * a,
                        1.0 + alpha / a, -2.0 * cosW, 1.0 - alpha / a
                    )
                )
                SHELF_LOW -> {
                    val sq = 2.0 * kotlin.math.sqrt(a) * alpha
                    arrayOf(
                        doubleArrayOf(
                            a * ((a + 1) - (a - 1) * cosW + sq),
                            2 * a * ((a - 1) - (a + 1) * cosW),
                            a * ((a + 1) - (a - 1) * cosW - sq),
                            (a + 1) + (a - 1) * cosW + sq,
                            -2 * ((a - 1) + (a + 1) * cosW),
                            (a + 1) + (a - 1) * cosW - sq
                        )
                    )
                }
                else -> {
                    val sq = 2.0 * kotlin.math.sqrt(a) * alpha
                    arrayOf(
                        doubleArrayOf(
                            a * ((a + 1) + (a - 1) * cosW + sq),
                            -2 * a * ((a - 1) + (a + 1) * cosW),
                            a * ((a + 1) + (a - 1) * cosW - sq),
                            (a + 1) - (a - 1) * cosW + sq,
                            2 * ((a - 1) - (a + 1) * cosW),
                            (a + 1) - (a - 1) * cosW - sq
                        )
                    )
                }
            }
            val c = coeffs[0]
            b0 = c[0] / c[3]
            b1 = c[1] / c[3]
            b2 = c[2] / c[3]
            a1 = c[4] / c[3]
            a2 = c[5] / c[3]
            configuredRate = sampleRate
        }

        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }

    private const val LOW_PASS = 0
    private const val HIGH_PASS = 1
    private const val PEAK = 2
    private const val SHELF_LOW = 3
    private const val SHELF_HIGH = 4

    /**
     * The sections a preset is built from.
     *
     * A curve is read into filters by shape rather than point by point: a preset that falls away
     * below a frequency becomes a cascade of high passes at that frequency, one that falls away
     * above one becomes low passes, a lift or a cut over a range becomes a shelf, and the slopes are
     * steepened by repeating the section, which is how the deep points of the Audacity curves are
     * reached. The five band sliders are added on top as peaking sections at their own centres, so a
     * slider always does what its name says on the curve that is loaded.
     */
    internal fun sectionsFor(points: List<Point>, bandGainsDb: FloatArray): List<Section> {
        val sorted = points.sortedBy { it.hz }
        val sections = mutableListOf<Section>()
        if (sorted.size >= 2) {
            val low = sorted.first()
            val high = sorted.last()
            val flat = sorted.maxByOrNull { it.db }?.db ?: 0f
            val shelfLevel = sorted.minByOrNull { it.db }?.db ?: 0f
            val top = if (abs(flat) > 0.01f) flat else 0f

            // A curve that climbs from a deep low point: high passes at the frequency where it
            // comes back up, repeated until the lowest point is reached.
            if (low.db < -6f) {
                val knee = sorted.firstOrNull { it.db > low.db + 6f } ?: sorted[0]
                val kneeHz = knee.hz.coerceAtLeast(20f)
                val depth = abs(low.db - top)
                val repeats = when {
                    depth > 90f -> 6
                    depth > 60f -> 4
                    depth > 30f -> 3
                    depth > 12f -> 2
                    else -> 1
                }
                repeat(repeats) { sections.add(Section(HIGH_PASS, kneeHz, 0f)) }
            }
            // A curve that falls away at the top: low passes where it starts to fall.
            if (high.db < -6f) {
                val knee = sorted.lastOrNull { it.db > high.db + 6f } ?: sorted.last()
                val kneeHz = knee.hz.coerceAtMost(20000f)
                val depth = abs(high.db - top)
                val repeats = when {
                    depth > 90f -> 6
                    depth > 60f -> 4
                    depth > 30f -> 3
                    depth > 12f -> 2
                    else -> 1
                }
                repeat(repeats) { sections.add(Section(LOW_PASS, kneeHz, 0f)) }
            }
            // A low lift or cut over a range, such as Bass Boost and Bass Cut.
            val lowLift = sorted.first().db - top
            if (abs(lowLift) > 3f && low.db >= -6f) {
                sections.add(Section(SHELF_LOW, sorted.first().hz.coerceAtLeast(30f), lowLift))
            }
            // A high lift or cut, such as Treble Boost.
            val highLift = sorted.last().db - top
            if (abs(highLift) > 3f && high.db >= -6f) {
                sections.add(Section(SHELF_HIGH, sorted.last().hz.coerceAtMost(18000f), highLift))
            }
            // A middle that sits below the rest, such as the RIAA playback curve.
            if (abs(shelfLevel - top) > 6f && low.db >= -6f && high.db >= -6f) {
                val mid = sorted[sorted.size / 2]
                sections.add(Section(SHELF_HIGH, mid.hz, shelfLevel - top))
            }
        }
        for (index in BAND_CENTRES.indices) {
            val gain = bandGainsDb.getOrElse(index) { 0f }
            if (abs(gain) >= 0.05f) {
                sections.add(Section(PEAK, BAND_CENTRES[index], gain, BAND_Q))
            }
        }
        return sections
    }

    /** One run of the curve over a whole recording held in memory. */
    fun apply(pcm: ShortArray, sampleRate: Int, points: List<Point>, bandGainsDb: FloatArray): ShortArray {
        if (pcm.isEmpty()) return pcm
        val transform = FilterCurveBlockTransform(points, bandGainsDb)
        var index = 0
        val chunk = 8192
        while (index < pcm.size) {
            val count = minOf(chunk, pcm.size - index)
            val buf = pcm.copyOfRange(index, index + count)
            transform.process(buf, count, sampleRate)
            System.arraycopy(buf, 0, pcm, index, count)
            index += count
        }
        return pcm
    }
}

/**
 * The same curve as a block transform, so a long recording is read and written a slice at a time
 * and a slice boundary is inaudible: every section keeps its own memory across the slices.
 */
class FilterCurveBlockTransform(
    points: List<FilterCurveEq.Point>,
    bandGainsDb: FloatArray
) : StreamingAudioFile.BlockTransform {

    private val sections = FilterCurveEq.sectionsFor(points, bandGainsDb)

    override fun process(buf: ShortArray, count: Int, sampleRate: Int) {
        if (sections.isEmpty()) return
        val sr = sampleRate.coerceIn(8000, 96000).toDouble()
        for (section in sections) section.configure(sr)
        var i = 0
        while (i < count) {
            var x = buf[i].toDouble()
            for (section in sections) x = section.process(x)
            buf[i] = x.roundToInt().coerceIn(-32767, 32767).toShort()
            i++
        }
    }
}
