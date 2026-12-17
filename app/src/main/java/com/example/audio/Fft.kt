package com.example.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Minimal complex array pair. */
class ComplexArray(val n: Int) {
    val re = FloatArray(n)
    val im = FloatArray(n)
}

/**
 * Real-input FFT of size 2*half, matching numpy's rfft/irfft conventions (forward unnormalised,
 * inverse scaled by 1/n) so results can be compared against the Python reference directly.
 *
 * Implemented as a complex FFT of half points plus the standard real-FFT twiddle step, which
 * keeps the mixed-radix core small: 480 = 2^5 * 3 * 5.
 */
class Fft(val half: Int) {
    private val n = 2 * half
    private val cosTab = DoubleArray(n / 2 + 1) { cos(2.0 * PI * it / n) }
    private val sinTab = DoubleArray(n / 2 + 1) { sin(2.0 * PI * it / n) }

    /** x: n real samples -> out: n/2+1 complex bins, numpy rfft convention. */
    fun realForward(x: FloatArray, out: ComplexArray) {
        val m = half
        val r = DoubleArray(m) { x[2 * it].toDouble() }
        val i = DoubleArray(m) { x[2 * it + 1].toDouble() }
        transform(r, i, false)
        out.re[0] = (r[0] + i[0]).toFloat()
        out.im[0] = 0f
        for (k in 1 until m) {
            val aRe = r[k]; val aIm = i[k]
            val bRe = r[m - k]; val bIm = -i[m - k]
            val tRe = 0.5 * (aRe + bRe)
            val tIm = 0.5 * (aIm + bIm)
            val uRe = 0.5 * (aRe - bRe)
            val uIm = 0.5 * (aIm - bIm)
            // v = W * u, W = exp(-i*2*pi*k/n) = (wr, wi) with wi = -sin
            val wr = cosTab[k]; val wi = -sinTab[k]
            val vRe = wr * uRe - wi * uIm
            val vIm = wr * uIm + wi * uRe
            // -i * v
            out.re[k] = (tRe + vIm).toFloat()
            out.im[k] = (tIm - vRe).toFloat()
        }
        out.re[m] = (r[0] - i[0]).toFloat()
        out.im[m] = 0f
    }

    /** spec: n/2+1 bins -> out: n real samples, numpy irfft convention (1/n scaling). */
    fun realInverse(spec: ComplexArray, out: FloatArray) {
        val m = half
        val r = DoubleArray(m)
        val i = DoubleArray(m)
        r[0] = 0.5 * (spec.re[0] + spec.re[m]).toDouble()
        i[0] = 0.5 * (spec.re[0] - spec.re[m]).toDouble()
        for (k in 1 until m) {
            val aRe = spec.re[k].toDouble(); val aIm = spec.im[k].toDouble()
            val bRe = spec.re[m - k].toDouble(); val bIm = -spec.im[m - k].toDouble()
            val sRe = aRe + bRe; val sIm = aIm + bIm      // A + conj(Z[m-k]) = S
            val dRe = aRe - bRe; val dIm = aIm - bIm      // D
            // A = 0.5*S + 0.5*i*D*conj(W)
            val cwR = cosTab[k]; val cwI = sinTab[k]      // conj(W) = (cos, +sin)
            val pRe = dRe * cwR - dIm * cwI
            val pIm = dRe * cwI + dIm * cwR
            // i*p = (-pIm, pRe)
            r[k] = 0.5 * sRe - 0.5 * pIm
            i[k] = 0.5 * sIm + 0.5 * pRe
        }
        transform(r, i, true)
        val inv = 1.0 / half
        for (k in 0 until m) {
            out[2 * k] = (r[k] * inv).toFloat()
            out[2 * k + 1] = (i[k] * inv).toFloat()
        }
    }

    private fun transform(r: DoubleArray, i: DoubleArray, inverse: Boolean) {
        val size = r.size
        if (size <= 1) return
        val p = smallestFactor(size)
        if (p == size) {
            val rr = r.copyOf(); val ii = i.copyOf()
            val sign = if (inverse) 1.0 else -1.0
            for (k in 0 until size) {
                var sr = 0.0; var si = 0.0
                for (m in 0 until size) {
                    val ang = 2.0 * PI * ((k.toLong() * m) % size) / size * sign
                    val c = cos(ang); val s = sin(ang)
                    sr += rr[m] * c - ii[m] * s
                    si += rr[m] * s + ii[m] * c
                }
                r[k] = sr; i[k] = si
            }
            return
        }
        val m = size / p
        val subR = Array(p) { DoubleArray(m) }
        val subI = Array(p) { DoubleArray(m) }
        for (q in 0 until p) for (j in 0 until m) {
            subR[q][j] = r[q + p * j]
            subI[q][j] = i[q + p * j]
        }
        for (q in 0 until p) transform(subR[q], subI[q], inverse)
        val outR = DoubleArray(size)
        val outI = DoubleArray(size)
        val sign = if (inverse) 1.0 else -1.0
        for (k in 0 until size) {
            var sr = 0.0; var si = 0.0
            for (q in 0 until p) {
                val ang = 2.0 * PI * ((k.toLong() * q) % size) / size * sign
                val c = cos(ang); val s = sin(ang)
                val xr = subR[q][k % m]; val xi = subI[q][k % m]
                sr += xr * c - xi * s
                si += xr * s + xi * c
            }
            outR[k] = sr; outI[k] = si
        }
        for (k in 0 until size) { r[k] = outR[k]; i[k] = outI[k] }
    }

    private fun smallestFactor(v: Int): Int {
        var f = 2
        while (f * f <= v) {
            if (v % f == 0) return f
            f++
        }
        return v
    }
}
