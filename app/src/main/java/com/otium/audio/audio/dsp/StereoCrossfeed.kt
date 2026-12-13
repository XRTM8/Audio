package com.otium.audio.audio.dsp

import kotlin.math.exp

/**
 * Pure Kotlin Headphone Crossfeed (Bauer/Meier-style).
 * Blends a low-passed, ~0.3ms delayed cross-channel signal to reduce
 * extreme stereo fatigue on headphones without muddying the center image.
 * Zero allocations on the real-time audio thread.
 */
class StereoCrossfeed {

    var enabled: Boolean = false
    var outLeft: Float = 0f
        private set
    var outRight: Float = 0f
        private set

    private var delaySamples = 13
    private val delayBufL = FloatArray(64)
    private val delayBufR = FloatArray(64)
    private var delayIdx = 0

    private var lpAlpha = 0.1f
    private var lpStateL = 0f
    private var lpStateR = 0f

    fun configure(sampleRateHz: Int) {
        val sr = sampleRateHz.coerceAtLeast(8_000)
        delaySamples = ((sr * 0.0003f).toInt()).coerceIn(1, delayBufL.size - 1)
        // 1-pole lowpass around ~700 Hz
        val fc = 700f
        lpAlpha = (1f - exp((-2.0 * Math.PI * fc / sr).toFloat())).coerceIn(0.01f, 0.99f)
        reset()
    }

    fun reset() {
        delayBufL.fill(0f)
        delayBufR.fill(0f)
        delayIdx = 0
        lpStateL = 0f
        lpStateR = 0f
        outLeft = 0f
        outRight = 0f
    }

    fun process(left: Float, right: Float) {
        if (!enabled) {
            outLeft = left
            outRight = right
            return
        }

        delayBufL[delayIdx] = left
        delayBufR[delayIdx] = right

        val readIdx = (delayIdx - delaySamples + delayBufL.size) % delayBufL.size
        val delayedL = delayBufL[readIdx]
        val delayedR = delayBufR[readIdx]

        lpStateL += lpAlpha * (delayedL - lpStateL)
        lpStateR += lpAlpha * (delayedR - lpStateR)

        delayIdx = (delayIdx + 1) % delayBufL.size

        // Subtle 22% cross-feed with 0.86 direct gain to preserve headroom
        outLeft = left * 0.86f + lpStateR * 0.22f
        outRight = right * 0.86f + lpStateL * 0.22f
    }
}
