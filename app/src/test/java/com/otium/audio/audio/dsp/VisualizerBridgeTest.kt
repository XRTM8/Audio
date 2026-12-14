package com.otium.audio.audio.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class VisualizerBridgeTest {

    @Test
    fun computeSpectrumGoertzel_detectsTargetFrequencyBand() {
        val sampleRate = 44_100
        val n = 2048
        val freqHz = 1100f // Matches BAND_CENTERS_HZ[9] = 1100f
        val samples = FloatArray(n) { i ->
            sin(2.0 * PI * freqHz * i / sampleRate).toFloat()
        }

        val bands = VisualizerBridge.computeSpectrumGoertzel(samples, n, sampleRate)
        assertEquals(16, bands.size)

        val targetBand = bands[9] // 1100 Hz
        val lowBand = bands[0]    // 32 Hz
        val highBand = bands[15]  // 12000 Hz

        assertTrue("1100 Hz band should have high energy (was $targetBand)", targetBand > 0.5f)
        assertTrue("32 Hz band should be near zero (was $lowBand)", lowBand < 0.05f)
        assertTrue("12000 Hz band should be near zero (was $highBand)", highBand < 0.05f)
    }

    @Test
    fun computeSpectrumGoertzel_tooFewSamples_returnsZeros() {
        val bands = VisualizerBridge.computeSpectrumGoertzel(FloatArray(16) { 1f }, 16, 44_100)
        assertTrue(bands.all { it == 0f })
    }
}
