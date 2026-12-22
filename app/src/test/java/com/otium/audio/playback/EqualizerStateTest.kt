package com.otium.audio.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class EqualizerStateTest {

    @Test
    fun `auto preamp reduces effective preamp by max positive band boost`() {
        val bands = List(10) { idx ->
            EqualizerBand(idx.toShort(), 1000, if (idx == 0) 6.0f else 0f)
        }
        val state = EqualizerState(
            isEnabled = true,
            isAutoPreAmpEnabled = true,
            preAmpDb = 0f,
            bands = bands
        )
        assertEquals(-6.0f, state.effectivePreAmpDb, 0.01f)
    }

    @Test
    fun `loudness normalization adds clamped replay gain to effective preamp`() {
        val state = EqualizerState(
            isEnabled = true,
            isAutoPreAmpEnabled = true,
            isLoudnessNormalizationEnabled = true,
            trackReplayGainDb = -4.5f,
            preAmpDb = 1.0f
        )
        assertEquals(-3.5f, state.effectivePreAmpDb, 0.01f)
    }

    @Test
    fun `disabling loudness normalization ignores track replay gain`() {
        val state = EqualizerState(
            isEnabled = true,
            isAutoPreAmpEnabled = true,
            isLoudnessNormalizationEnabled = false,
            trackReplayGainDb = -7.0f,
            preAmpDb = 2.0f
        )
        assertEquals(2.0f, state.effectivePreAmpDb, 0.01f)
    }

    @Test
    fun `auto preamp includes headroom allowance for clarity reverb and chorus`() {
        val state = EqualizerState(
            isEnabled = true,
            isAutoPreAmpEnabled = true,
            preAmpDb = 0f,
            clarityStrength = 100,
            reverbStrength = 100,
            chorusStrength = 100
        )
        assertEquals(-3.5f, state.effectivePreAmpDb, 0.01f)
    }
}
