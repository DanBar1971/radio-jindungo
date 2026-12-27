package pt.jindungo.radio

import kotlin.math.*

/** Magnitudes from Android's signed 8-bit FFT, excluding DC and Nyquist. */
object SpectrumBands {
    const val COUNT = 16
    fun levels(fft: ByteArray): FloatArray {
        val result = FloatArray(COUNT)
        val bins = fft.size / 2
        if(bins <= 1) return result
        // Logarithmic grouping, with at least one bin where resolution allows.
        for(i in 0 until COUNT) {
            val low = bins.toDouble().pow(i.toDouble() / COUNT).toInt().coerceIn(1,bins-1)
            val high = bins.toDouble().pow((i+1).toDouble() / COUNT).toInt().coerceIn(low+1,bins)
            var peak = 0.0
            for(k in low until high) {
                val re = fft[2*k].toDouble()
                val im = fft[2*k+1].toDouble()
                peak = max(peak,hypot(re,im))
            }
            result[i] = (ln1p(peak) / ln1p(181.0)).toFloat().coerceIn(0f,1f)
        }
        return result
    }
}
