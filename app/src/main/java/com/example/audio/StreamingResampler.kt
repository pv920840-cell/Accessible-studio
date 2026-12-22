package com.example.audio

/**
 * Resamples audio that arrives in pieces, one piece at a time, so a long recording never has to be
 * resampled in one go.
 *
 * It uses the same straight-line interpolation the app already uses for a whole recording: an
 * output sample sits at a fractional position between two input samples and is mixed from them.
 * The only extra thing it carries between pieces is the last input sample, so the join between two
 * pieces has no seam and no click.
 */
class StreamingResampler(private val fromRate: Int, private val toRate: Int) {

    private var previous: Short = 0
    private var previousIndex = -1L
    private var nextOutput = 0L
    private var base = 0L

    /** True when no work is needed at all and pieces can be passed straight through. */
    val passthrough: Boolean get() = fromRate == toRate

    /**
     * Feeds one piece of input. [sink] is called with each piece of output as it is ready, so
     * nothing accumulates.
     */
    fun process(chunk: ShortArray, count: Int, sink: (ShortArray, Int) -> Unit) {
        if (count <= 0) return
        if (passthrough) {
            sink(chunk, count)
            base += count.toLong()
            previous = chunk[count - 1]
            previousIndex = base - 1L
            return
        }
        val expected = ((count.toDouble() * toRate.toDouble() / fromRate.toDouble()) + 2.0).toInt()
        var out = ShortArray(maxOf(16, expected))
        var produced = 0
        while (true) {
            val position = nextOutput.toDouble() * fromRate.toDouble() / toRate.toDouble()
            val index = position.toInt().toLong()
            val fraction = position - index
            if (index + 1L >= base + count) break
            val a = sampleAt(index, chunk, count)
            val b = sampleAt(index + 1L, chunk, count)
            if (produced >= out.size) {
                val bigger = ShortArray(out.size * 2)
                System.arraycopy(out, 0, bigger, 0, out.size)
                out = bigger
            }
            out[produced] = (a + (b - a) * fraction).toInt().coerceIn(-32768, 32767).toShort()
            produced++
            nextOutput++
        }
        base += count.toLong()
        previous = chunk[count - 1]
        previousIndex = base - 1L
        if (produced > 0) sink(out, produced)
    }

    /** Whatever is still held after the last piece, so the tail is not lost. */
    fun finish(sink: (ShortArray, Int) -> Unit) {
        if (passthrough) return
        val out = ShortArray(4)
        var produced = 0
        while (true) {
            val position = nextOutput.toDouble() * fromRate.toDouble() / toRate.toDouble()
            val index = position.toInt().toLong()
            if (index > previousIndex) break
            out[produced] = previous
            produced++
            nextOutput++
            if (produced >= out.size) break
        }
        if (produced > 0) sink(out, produced)
    }

    private fun sampleAt(index: Long, chunk: ShortArray, count: Int): Double {
        if (index == previousIndex) return previous.toDouble()
        val offset = index - base
        if (offset < 0L || offset >= count.toLong()) {
            return if (offset < 0L) previous.toDouble() else chunk[count - 1].toDouble()
        }
        return chunk[offset.toInt()].toDouble()
    }
}
