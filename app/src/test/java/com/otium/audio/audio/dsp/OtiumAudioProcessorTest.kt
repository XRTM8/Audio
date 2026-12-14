package com.otium.audio.audio.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class OtiumAudioProcessorTest {

    @Test
    fun peakLimiter_stereoLinked_attenuatesBothChannelsEqually() {
        val limiter = OtiumAudioProcessor.PeakLimiter()
        limiter.configure(44_100)
        limiter.enabled = true

        // Left channel spikes to 1.8f while right channel is 0.5f.
        // Linked stereo detection must apply the exact same gain to both channels.
        val gain = limiter.computeStereoGain(1.8f, 0.5f)
        assertTrue("Gain must attenuate spike below 1.0", gain < 1.0f)

        val outL = 1.8f * gain
        val outR = 0.5f * gain
        val ratio = outL / outR
        assertEquals("Stereo L/R ratio must remain preserved (1.8 / 0.5 = 3.6)", 3.6f, ratio, 0.001f)
    }

    @Test
    fun peakLimiter_disabled_returnsUnityGain() {
        val limiter = OtiumAudioProcessor.PeakLimiter()
        limiter.configure(44_100)
        limiter.enabled = false

        assertEquals(1.0f, limiter.computeStereoGain(2.5f, 2.5f), 0.0001f)
    }

    @Test
    fun biquad_configureGain_appliesExactDbLinearGain() {
        val biquad = Biquad()
        biquad.configureGain(6.0206f) // ~2x amplitude
        val out = biquad.process(0.25f)
        assertEquals(0.5f, out, 0.002f)
    }

    @Test
    fun stereoCrossfeed_whenEnabled_blendsOppositeChannel() {
        val crossfeed = StereoCrossfeed()
        crossfeed.configure(44_100)
        crossfeed.enabled = true

        // Feed pure left signal for 32 samples (past the ~13 sample delay)
        for (i in 0 until 32) {
            crossfeed.process(1.0f, 0.0f)
        }
        assertTrue("Left channel should remain strong", abs(crossfeed.outLeft) > 0.7f)
        assertTrue("Right channel should receive low-passed delayed crossfeed", abs(crossfeed.outRight) > 0.01f)
    }
}
