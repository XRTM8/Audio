package com.otium.audio.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackGainCoordinatorTest {

    @Test
    fun multipliesAllFactorsWithoutClobbering() {
        val coordinator = PlaybackGainCoordinator()
        assertEquals(1f, coordinator.effectiveGain.value, 0.0001f)

        coordinator.setSleepTimerFactor(0.5f)
        assertEquals(0.5f, coordinator.effectiveGain.value, 0.0001f)

        coordinator.setCrossfadeFactor(0.5f)
        assertEquals(0.25f, coordinator.effectiveGain.value, 0.0001f)

        coordinator.setTransportFadeFactor(0.4f)
        assertEquals(0.10f, coordinator.effectiveGain.value, 0.0001f)

        // Resetting transport fade must preserve sleep timer and crossfade attenuation
        coordinator.setTransportFadeFactor(1f)
        assertEquals(0.25f, coordinator.effectiveGain.value, 0.0001f)

        coordinator.resetAll()
        assertEquals(1f, coordinator.effectiveGain.value, 0.0001f)
    }

    @Test
    fun clampsOutOfRangeFactors() {
        val coordinator = PlaybackGainCoordinator()
        coordinator.setCrossfadeFactor(2.5f)
        coordinator.setTransportFadeFactor(-1f)
        assertEquals(0f, coordinator.effectiveGain.value, 0.0001f)

        coordinator.setTransportFadeFactor(1.5f)
        assertEquals(1f, coordinator.effectiveGain.value, 0.0001f)
    }
}
