package com.orora.player

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Radix-2 FFT, power of two — mirrors the Swift vDSP fallback with magnitudes doubled
 *  (pre/post-scale parity). Computes a real FFT in Double internally and returns
 *  FloatArray magnitudes for the first `size/2 + 1` bins.
 *
 *  Perf: the Hann window and every stage's twiddle factors are precomputed in the
 *  constructor — the spectrum loop used to pay 2048 cos + a sin/cos per butterfly
 *  on EVERY 20 ms tick. `magnitudeInto` writes into a caller-owned output array and
 *  reuses internal scratch buffers (NOT thread-safe; single-caller use, i.e. the
 *  spectrum loop). `magnitude` keeps the original public API for any other caller. */
class Fft(private val size: Int) {
    private val log2: Int = kotlin.math.log2(size.toDouble()).toInt()
    private val hann = DoubleArray(size)
    private val twiddleCos: DoubleArray
    private val twiddleSin: DoubleArray
    private val re = DoubleArray(size)
    private val im = DoubleArray(size)

    init {
        require(size == (1 shl log2) && size >= 4) { "FFT size must be a power of two (>= 4)" }
        // Round-6 E7: PERIODIC Hann (denominator `size`, not `size - 1`) — exact
        // match with the desktop Spectrum.swift periodicHann. The symmetric window
        // shifted the coherent gain slightly and skewed the 0 dB normalization
        // calibration (norm = N·refAmp assumes the periodic window).
        for (i in 0 until size) hann[i] = 0.5 * (1.0 - Math.cos(2.0 * Math.PI * i / size))
        // Stage m = 2,4,…,size contributes m/2 twiddles (angles -2πj/m for j < m/2);
        // cumulative stage offsets make one flat table of size-1 entries.
        twiddleCos = DoubleArray(size - 1); twiddleSin = DoubleArray(size - 1)
        var m = 2; var off = 0
        while (m <= size) {
            val halfLen = m / 2
            for (j in 0 until halfLen) {
                val ang = -2.0 * Math.PI * j / m
                twiddleCos[off + j] = Math.cos(ang); twiddleSin[off + j] = Math.sin(ang)
            }
            off += halfLen; m = m shl 1
        }
    }

    fun magnitude(input: FloatArray): FloatArray {
        val out = FloatArray(size / 2 + 1)
        magnitudeInto(input, out)
        return out
    }

    /** Hot-path variant: magnitudes (doubled, as in `magnitude`) into `out`
     *  (length ≥ size/2 + 1), reusing internal scratch. Not thread-safe. */
    fun magnitudeInto(input: FloatArray, out: FloatArray) {
        for (i in 0 until size) { re[i] = input[i].toDouble() * hann[i]; im[i] = 0.0 }
        // bit-reversal permutation
        var j = 0; for (i in 1 until size) { var bit = size shr 1
            while (j and bit != 0) { j -= bit; bit = bit shr 1 }; j += bit
            if (i < j) { val t = re[i]; re[i] = re[j]; re[j] = t
                val u = im[i]; im[i] = im[j]; im[j] = u }
        }
        var m = 2; var off = 0
        while (m <= size) { val halfLen = m / 2
            var i0 = 0; while (i0 < size) { for (j2 in 0 until halfLen) {
                    val wr = twiddleCos[off + j2]; val wi = twiddleSin[off + j2]
                    val xr = re[i0 + j2]; val xi = im[i0 + j2]
                    val trx = re[i0 + j2 + halfLen]; val tix = im[i0 + j2 + halfLen]
                    val tr2 = trx * wr - tix * wi; val ti2 = trx * wi + tix * wr
                    re[i0 + j2] = xr + tr2; im[i0 + j2] = xi + ti2
                    re[i0 + j2 + halfLen] = xr - tr2; im[i0 + j2 + halfLen] = xi - ti2 }
                i0 += m }
            off += halfLen; m = m shl 1 }
        for (i in 0 until minOf(out.size, size / 2 + 1)) { val v = sqrt(re[i] * re[i] + im[i] * im[i]).toFloat(); out[i] = v * 2f }
    }
}