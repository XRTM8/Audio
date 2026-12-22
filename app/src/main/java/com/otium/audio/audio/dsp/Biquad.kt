package com.otium.audio.audio.dsp

import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Transposed direct form II biquad section.
 *
 * Coefficients follow the RBJ Audio EQ Cookbook. Transposed form II is used because it is
 * numerically well behaved with 32-bit floats and needs only two state values per channel.
 */
class Biquad {

    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f

    private var z1 = 0f
    private var z2 = 0f

    fun configurePeaking(sampleRateHz: Int, centreHz: Float, gainDb: Float, q: Float) {
        val sr = sampleRateHz.coerceAtLeast(8_000)
        val fc = centreHz.coerceIn(10f, sr * 0.45f)
        val safeQ = q.coerceAtLeast(0.1f)
        val amp = 10f.pow(gainDb / 40f)
        val omega = 2.0 * Math.PI * fc / sr
        val sinOmega = sin(omega).toFloat()
        val cosOmega = cos(omega).toFloat()
        val alpha = sinOmega / (2f * safeQ)

        val a0 = 1f + alpha / amp
        b0 = (1f + alpha * amp) / a0
        b1 = (-2f * cosOmega) / a0
        b2 = (1f - alpha * amp) / a0
        a1 = (-2f * cosOmega) / a0
        a2 = (1f - alpha / amp) / a0
    }

    fun configureLowShelf(sampleRateHz: Int, freqHz: Float, gainDb: Float, slope: Float = 0.8f) {
        val sr = sampleRateHz.coerceAtLeast(8_000)
        val fc = freqHz.coerceIn(10f, sr * 0.45f)
        val s = slope.coerceIn(0.1f, 2.0f)
        val amp = 10f.pow(gainDb / 40f)
        val omega = 2.0 * Math.PI * fc / sr
        val sinOmega = sin(omega).toFloat()
        val cosOmega = cos(omega).toFloat()
        val alpha = (sinOmega / 2f) * sqrt(((amp + 1f / amp) * (1f / s - 1f) + 2f).coerceAtLeast(0.0001f))
        val twoSqrtAmpAlpha = 2f * sqrt(amp) * alpha

        val a0 = (amp + 1f) + (amp - 1f) * cosOmega + twoSqrtAmpAlpha
        b0 = (amp * ((amp + 1f) - (amp - 1f) * cosOmega + twoSqrtAmpAlpha)) / a0
        b1 = (2f * amp * ((amp - 1f) - (amp + 1f) * cosOmega)) / a0
        b2 = (amp * ((amp + 1f) - (amp - 1f) * cosOmega - twoSqrtAmpAlpha)) / a0
        a1 = (-2f * ((amp - 1f) + (amp + 1f) * cosOmega)) / a0
        a2 = ((amp + 1f) + (amp - 1f) * cosOmega - twoSqrtAmpAlpha) / a0
    }

    fun configureHighShelf(sampleRateHz: Int, freqHz: Float, gainDb: Float, slope: Float = 0.7f) {
        val sr = sampleRateHz.coerceAtLeast(8_000)
        val fc = freqHz.coerceIn(10f, sr * 0.45f)
        val s = slope.coerceIn(0.1f, 2.0f)
        val amp = 10f.pow(gainDb / 40f)
        val omega = 2.0 * Math.PI * fc / sr
        val sinOmega = sin(omega).toFloat()
        val cosOmega = cos(omega).toFloat()
        val alpha = (sinOmega / 2f) * sqrt(((amp + 1f / amp) * (1f / s - 1f) + 2f).coerceAtLeast(0.0001f))
        val twoSqrtAmpAlpha = 2f * sqrt(amp) * alpha

        val a0 = (amp + 1f) - (amp - 1f) * cosOmega + twoSqrtAmpAlpha
        b0 = (amp * ((amp + 1f) + (amp - 1f) * cosOmega + twoSqrtAmpAlpha)) / a0
        b1 = (-2f * amp * ((amp - 1f) + (amp + 1f) * cosOmega)) / a0
        b2 = (amp * ((amp + 1f) + (amp - 1f) * cosOmega - twoSqrtAmpAlpha)) / a0
        a1 = (2f * ((amp - 1f) - (amp + 1f) * cosOmega)) / a0
        a2 = ((amp + 1f) - (amp - 1f) * cosOmega - twoSqrtAmpAlpha) / a0
    }

    fun configureHighPass(sampleRateHz: Int, freqHz: Float, q: Float = 0.7071f) {
        val sr = sampleRateHz.coerceAtLeast(8_000)
        val fc = freqHz.coerceIn(10f, sr * 0.45f)
        val safeQ = q.coerceAtLeast(0.1f)
        val omega = 2.0 * Math.PI * fc / sr
        val sinOmega = sin(omega).toFloat()
        val cosOmega = cos(omega).toFloat()
        val alpha = sinOmega / (2f * safeQ)

        val a0 = 1f + alpha
        b0 = ((1f + cosOmega) / 2f) / a0
        b1 = (-(1f + cosOmega)) / a0
        b2 = ((1f + cosOmega) / 2f) / a0
        a1 = (-2f * cosOmega) / a0
        a2 = (1f - alpha) / a0
    }

    fun configureLowPass(sampleRateHz: Int, freqHz: Float, q: Float = 0.7071f) {
        val sr = sampleRateHz.coerceAtLeast(8_000)
        val fc = freqHz.coerceIn(10f, sr * 0.45f)
        val safeQ = q.coerceAtLeast(0.1f)
        val omega = 2.0 * Math.PI * fc / sr
        val sinOmega = sin(omega).toFloat()
        val cosOmega = cos(omega).toFloat()
        val alpha = sinOmega / (2f * safeQ)

        val a0 = 1f + alpha
        b0 = ((1f - cosOmega) / 2f) / a0
        b1 = (1f - cosOmega) / a0
        b2 = ((1f - cosOmega) / 2f) / a0
        a1 = (-2f * cosOmega) / a0
        a2 = (1f - alpha) / a0
    }

    fun configureGain(gainDb: Float) {
        val linear = 10f.pow(gainDb / 20f)
        b0 = linear
        b1 = 0f
        b2 = 0f
        a1 = 0f
        a2 = 0f
    }

    fun reset() {
        z1 = 0f
        z2 = 0f
    }

    fun process(input: Float): Float {
        val output = b0 * input + z1
        z1 = b1 * input - a1 * output + z2
        z2 = b2 * input - a2 * output
        return output
    }
}
