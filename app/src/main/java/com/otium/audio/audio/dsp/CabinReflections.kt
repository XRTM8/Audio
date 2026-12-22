package com.otium.audio.audio.dsp

/**
 * Early-reflections spatial engine tuned to simulate a luxury multi-speaker car cabin.
 *
 * Unlike hall/room reverbs (25ms+ comb delays with long tails that smear transients),
 * a car cabin produces short, asymmetrical reflections (4.2ms–18.8ms) from glass and doors,
 * high-passed above ~220 Hz (keeping sub-bass completely tight and dry) and low-passed
 * around ~5.5 kHz (simulating leather/upholstery absorption).
 *
 * Zero heap allocations inside [process].
 */
class CabinReflections {

    var outLeft: Float = 0f
        private set
    var outRight: Float = 0f
        private set

    private var sampleRateHz: Int = 44_100

    // Buffer sized for 25ms at up to 192 kHz (4800 samples)
    private val bufSize = 5120
    private val bufL = FloatArray(bufSize)
    private val bufR = FloatArray(bufSize)
    private var writeIdx = 0

    // Asymmetrical reflection times (milliseconds) for glass/door surfaces
    private val tapMsL = floatArrayOf(4.2f, 6.8f, 9.7f, 12.4f, 15.1f, 17.9f)
    private val tapMsR = floatArrayOf(5.1f, 7.6f, 10.9f, 13.3f, 16.0f, 18.8f)
    private val tapGains = floatArrayOf(0.28f, -0.22f, 0.19f, -0.16f, 0.13f, -0.10f)

    private val tapSamplesL = IntArray(tapMsL.size)
    private val tapSamplesR = IntArray(tapMsR.size)

    private val hpL = Biquad()
    private val hpR = Biquad()
    private val lpL = Biquad()
    private val lpR = Biquad()

    init {
        configure(44_100)
    }

    fun configure(sampleRate: Int) {
        sampleRateHz = sampleRate.coerceAtLeast(8_000)
        for (i in tapMsL.indices) {
            tapSamplesL[i] = ((tapMsL[i] * sampleRateHz) / 1000f).toInt().coerceIn(1, bufSize - 1)
            tapSamplesR[i] = ((tapMsR[i] * sampleRateHz) / 1000f).toInt().coerceIn(1, bufSize - 1)
        }
        hpL.configureHighPass(sampleRateHz, 220f, 0.7071f)
        hpR.configureHighPass(sampleRateHz, 220f, 0.7071f)
        lpL.configureLowPass(sampleRateHz, 5_500f, 0.7071f)
        lpR.configureLowPass(sampleRateHz, 5_500f, 0.7071f)
        reset()
    }

    fun reset() {
        bufL.fill(0f)
        bufR.fill(0f)
        writeIdx = 0
        hpL.reset()
        hpR.reset()
        lpL.reset()
        lpR.reset()
        outLeft = 0f
        outRight = 0f
    }

    /**
     * @param strength 0..100 wet intensity.
     */
    fun process(left: Float, right: Float, strength: Int) {
        if (strength <= 0) {
            outLeft = left
            outRight = right
            return
        }

        // High-pass input so sub-bass never enters cabin reflections
        val cleanL = hpL.process(left)
        val cleanR = hpR.process(right)

        bufL[writeIdx] = cleanL
        bufR[writeIdx] = cleanR

        var reflL = 0f
        var reflR = 0f
        for (i in tapGains.indices) {
            var rIdxL = writeIdx - tapSamplesL[i]
            if (rIdxL < 0) rIdxL += bufSize
            var rIdxR = writeIdx - tapSamplesR[i]
            if (rIdxR < 0) rIdxR += bufSize

            val gain = tapGains[i]
            reflL += bufL[rIdxL] * gain
            reflR += bufR[rIdxR] * gain
        }

        // Gentle upholstery damping
        val dampL = lpL.process(reflL)
        val dampR = lpR.process(reflR)

        writeIdx = if (writeIdx + 1 >= bufSize) 0 else writeIdx + 1

        val wetMix = (strength / 100f).coerceIn(0f, 1f)
        // Cross-blend slightly for cohesive cabin surround feel
        val wetL = dampL * 0.78f + dampR * 0.22f
        val wetR = dampR * 0.78f + dampL * 0.22f

        val dryAmount = 1f - wetMix * 0.10f
        val wetAmount = wetMix * 0.52f
        outLeft = left * dryAmount + wetL * wetAmount
        outRight = right * dryAmount + wetR * wetAmount
    }
}
