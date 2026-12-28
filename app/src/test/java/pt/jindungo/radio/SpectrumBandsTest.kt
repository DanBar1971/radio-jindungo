package pt.jindungo.radio

import org.junit.Assert.*
import org.junit.Test

class SpectrumBandsTest {
    @Test fun silenceDoesNotAnimate() {
        assertTrue(SpectrumBands.levels(ByteArray(1024)).all { it == 0f })
        assertTrue(SpectrumBands.levels(ByteArray(0)).all { it == 0f })
    }
    @Test fun lowAndHighFrequenciesLightDifferentBands() {
        val low = ByteArray(1024).apply { this[4] = 100 }
        val high = ByteArray(1024).apply { this[800] = 100 }
        val a = SpectrumBands.levels(low)
        val b = SpectrumBands.levels(high)
        assertEquals(SpectrumBands.COUNT,a.size)
        assertTrue(a.indices.maxByOrNull { a[it] }!! < b.indices.maxByOrNull { b[it] }!!)
    }
    @Test fun signedSamplesAreBoundedAndDcIsIgnored() {
        val data = ByteArray(1024).apply { this[0] = 127; this[1] = 127 }
        assertTrue(SpectrumBands.levels(data).all { it == 0f })
        data[4] = -128; data[5] = -128
        val levels = SpectrumBands.levels(data)
        assertTrue(levels.any { it > 0f })
        assertTrue(levels.all { it in 0f..1f })
    }
}
