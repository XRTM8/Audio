package com.otium.audio.audio.dsp

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class BiquadTest {

    private fun measureRmsGain(biquad: Biquad, sampleRate: Int, freqHz: Double): Double {
        biquad.reset()
        val total = 4096
        val settle = 1024
        var inSq = 0.0
        var outSq = 0.0
        for (i in 0 until total) {
            val x = sin(2.0 * PI * freqHz * i / sampleRate).toFloat()
            val y = biquad.process(x)
            if (i >= settle) {
                inSq += x * x
                outSq += y * y
            }
        }
        return sqrt(outSq / inSq)
    }

    @Test
    fun lowShelf_boostsSubBassAndLeavesMidFlat() {
        val sr = 48_000
        val bq = Biquad().apply { configureLowShelf(sr, 55f, 6f, 0.8f) }
        val gain55 = measureRmsGain(bq, sr, 55.0)
        val gain1k = measureRmsGain(bq, sr, 1_000.0)
        assertTrue("55 Hz should be boosted clearly (got $gain55)", gain55 > 1.35)
        assertTrue("1 kHz should stay near unity (got $gain1k)", gain1k in 0.92..1.08)
    }

    @Test
    fun highShelf_boostsAirAndLeavesMidFlat() {
        val sr = 48_000
        val bq = Biquad().apply { configureHighShelf(sr, 11_500f, 6f, 0.7f) }
        val gain15k = measureRmsGain(bq, sr, 15_000.0)
        val gain500 = measureRmsGain(bq, sr, 500.0)
        assertTrue("15 kHz should be boosted clearly (got $gain15k)", gain15k > 1.35)
        assertTrue("500 Hz should stay near unity (got $gain500)", gain500 in 0.92..1.08)
    }

    @Test
    fun highPassAndLowPass_attenuateOppositeBands() {
        val sr = 48_000
        val hp = Biquad().apply { configureHighPass(sr, 220f, 0.7071f) }
        assertTrue("HP should attenuate 60 Hz", measureRmsGain(hp, sr, 60.0) < 0.2)
        assertTrue("HP should pass 2 kHz", measureRmsGain(hp, sr, 2_000.0) > 0.95)

        val lp = Biquad().apply { configureLowPass(sr, 5_500f, 0.7071f) }
        assertTrue("LP should pass 300 Hz", measureRmsGain(lp, sr, 300.0) > 0.95)
        assertTrue("LP should attenuate 16 kHz", measureRmsGain(lp, sr, 16_000.0) < 0.2)
    }
}
