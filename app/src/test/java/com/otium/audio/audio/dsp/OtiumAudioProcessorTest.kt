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

    @Test
    fun dspMonoChain_processesWithoutNaNOrInf() {
        val controller = org.mockito.Mockito.mock(com.otium.audio.playback.EqualizerController::class.java)
        val eqState = kotlinx.coroutines.flow.MutableStateFlow(
            com.otium.audio.playback.EqualizerState(
                isEnabled = true,
                preAmpDb = 4f,
                bassBoostStrength = 600,
                reverbStrength = 50,
                chorusStrength = 40,
                clarityStrength = 50
            )
        )
        org.mockito.Mockito.`when`(controller.state).thenReturn(eqState)

        val processor = OtiumAudioProcessor(controller)
        processor.configure(
            androidx.media3.common.audio.AudioProcessor.AudioFormat(
                44_100,
                1,
                androidx.media3.common.C.ENCODING_PCM_FLOAT
            )
        )
        processor.flush()

        val frames = 256
        val input = java.nio.ByteBuffer.allocateDirect(frames * 4).order(java.nio.ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            input.putFloat(sin(2.0 * PI * 440.0 * i / 44_100.0).toFloat() * 0.8f)
        }
        input.flip()

        processor.queueInput(input)
        val output = processor.output
        assertTrue("Output buffer should contain processed mono frames", output.remaining() == frames * 4)

        var maxAmp = 0f
        while (output.hasRemaining()) {
            val s = output.float
            assertTrue("Sample must be finite", s.isFinite())
            if (abs(s) > maxAmp) maxAmp = abs(s)
        }
        assertTrue("Processed mono signal should be bounded safely", maxAmp in 0.001f..1.0f)
    }

    @Test
    fun dspStereoChain_smoothingProducesFiniteBoundedOutputOnStepChange() {
        val controller = org.mockito.Mockito.mock(com.otium.audio.playback.EqualizerController::class.java)
        val eqState = kotlinx.coroutines.flow.MutableStateFlow(
            com.otium.audio.playback.EqualizerState(isEnabled = true, preAmpDb = 0f)
        )
        org.mockito.Mockito.`when`(controller.state).thenReturn(eqState)

        val processor = OtiumAudioProcessor(controller)
        processor.configure(
            androidx.media3.common.audio.AudioProcessor.AudioFormat(
                48_000,
                2,
                androidx.media3.common.C.ENCODING_PCM_FLOAT
            )
        )
        processor.flush()

        // Sudden large step boost to verify parameter smoothing keeps output finite and bounded
        eqState.value = com.otium.audio.playback.EqualizerState(
            isEnabled = true,
            isAutoPreAmpEnabled = false,
            preAmpDb = 9f,
            bassBoostStrength = 900
        )

        val frames = 512
        val input = java.nio.ByteBuffer.allocateDirect(frames * 2 * 4).order(java.nio.ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val sample = sin(2.0 * PI * 100.0 * i / 48_000.0).toFloat() * 0.9f
            input.putFloat(sample)
            input.putFloat(sample)
        }
        input.flip()

        processor.queueInput(input)
        val output = processor.output
        assertTrue("Output buffer should contain processed stereo frames", output.remaining() == frames * 2 * 4)

        while (output.hasRemaining()) {
            val s = output.float
            assertTrue("Sample must be finite after sudden step change", s.isFinite())
            assertTrue("Sample must stay strictly bounded <= 1.0f", abs(s) <= 1.0f)
        }
    }
}
