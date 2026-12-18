package com.otium.audio.audio.dsp

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoEqParserTest {

    @Test
    fun parseTo10BandGains_parsesValidParametricEqProfile() {
        val sample = """
            Preamp: -6.2 dB
            Filter 1: ON PK Fc 105 Hz Gain 4.8 dB Q 0.70
            Filter 2: ON PK Fc 1000 Hz Gain -2.5 dB Q 1.40
            Filter 3: ON PK Fc 8000 Hz Gain 3.0 dB Q 2.00
        """.trimIndent()

        val gains = AutoEqParser.parseTo10BandGains(sample)
        assertNotNull(gains)
        val nonNull = gains!!
        assertTrue(nonNull.size == 10)
        // 125 Hz band (index 2) should be positive near 105 Hz filter
        assertTrue(nonNull[2] > 2.0f)
        // 1000 Hz band (index 5) should be negative
        assertTrue(nonNull[5] < -1.0f)
        // 8000 Hz band (index 8) should be positive
        assertTrue(nonNull[8] > 1.5f)
    }

    @Test
    fun parseTo10BandGains_returnsNullForInvalidText() {
        assertNull(AutoEqParser.parseTo10BandGains("Not an AutoEq file"))
        assertNull(AutoEqParser.parseTo10BandGains(""))
    }
}
