package com.otium.audio.audio.dsp

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CabinReflectionsTest {

    @Test
    fun impulse_producesEarlyReflectionInsideCabinWindowAndRemainsFinite() {
        val sr = 48_000
        val cabin = CabinReflections().apply { configure(sr) }

        var firstReflectionSample = -1
        for (i in 0 until 2_000) {
            val inp = if (i == 0) 1.0f else 0f
            cabin.process(inp, inp, strength = 80)
            assertTrue("Left output must be finite", cabin.outLeft.isFinite())
            assertTrue("Right output must be finite", cabin.outRight.isFinite())
            if (i >= 180 && firstReflectionSample == -1 && (abs(cabin.outLeft) > 0.01f || abs(cabin.outRight) > 0.01f)) {
                firstReflectionSample = i
            }
        }
        val firstMs = (firstReflectionSample * 1000.0) / sr
        assertTrue("Expected early reflection within 3.5..19.5ms, got ${firstMs}ms", firstMs in 3.5..19.5)
    }
}
