package com.otium.audio.audio.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.otium.audio.playback.EqualizerController
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/**
 * The whole playback chain in one processor: pre-amp, ten band equalizer, clarity enhancer,
 * stereo chorus, audiophile reverb, and a transparent peak limiter. It runs inside Media3's sink,
 * so the decoder and the output stay platform code while everything that shapes the sound belongs to us.
 */
@UnstableApi
class OtiumAudioProcessor(
    private val controller: EqualizerController
) : BaseAudioProcessor() {

    private var channelCount = 2
    private var sampleRateHz = 44_100
    private var encoding = C.ENCODING_PCM_16BIT

    private val filters = Array(BAND_FREQUENCIES_HZ.size) { Array(CHANNELS_MAX) { Biquad() } }
    private val bassBoostFilter = Array(CHANNELS_MAX) { Biquad() }
    private val deMudFilter = Array(CHANNELS_MAX) { Biquad() }
    private val sideHighPass = Biquad()
    private val exciterLp = Array(CHANNELS_MAX) { Biquad() }
    private val exciterDcState = FloatArray(CHANNELS_MAX)
    private val preAmp = Array(CHANNELS_MAX) { Biquad() }
    private var limiter = PeakLimiter()

    private val reverb = AudiophileReverb()
    private val chorus = StereoChorus()
    private val clarity = ClarityEnhancer()
    private val crossfeed = StereoCrossfeed()

    private var appliedGains = FloatArray(BAND_FREQUENCIES_HZ.size)
    private var targetGains = FloatArray(BAND_FREQUENCIES_HZ.size)
    private var appliedBassBoost = 0f
    private var targetBassBoost = 0f
    private var appliedVirtualizer = 0f
    private var targetVirtualizer = 0f
    private var bypass = true
    private var appliedPreAmpDb = 0f
    private var targetPreAmpDb = 0f
    private var paramSmoothCoeff = 0.01f
    private var lastSyncedState: com.otium.audio.playback.EqualizerState? = null
    private var lastSpectrumTimeMs: Long = 0L

    override fun onConfigure(inputAudioFormat: androidx.media3.common.audio.AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        channelCount = inputAudioFormat.channelCount
        sampleRateHz = inputAudioFormat.sampleRate
        encoding = inputAudioFormat.encoding
        if (channelCount > CHANNELS_MAX) return AudioProcessor.AudioFormat.NOT_SET

        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }

        // ~8ms control smoothing time constant to eliminate zipper noise on slider drags
        paramSmoothCoeff = (1.0 - exp(-1.0 / (0.008 * sampleRateHz))).toFloat().coerceIn(0.0005f, 0.25f)
        lastSyncedState = null
        rebuildFilters()
        syncFromController(immediate = true)
        limiter.configure(sampleRateHz)
        reverb.configure(sampleRateHz)
        chorus.configure(sampleRateHz)
        clarity.configure(sampleRateHz)
        crossfeed.configure(sampleRateHz)

        return inputAudioFormat
    }

    override fun onFlush() {
        lastSyncedState = null
        VisualizerBridge.reset()
        filters.forEach { perChannel -> perChannel.forEach { it.reset() } }
        bassBoostFilter.forEach { it.reset() }
        deMudFilter.forEach { it.reset() }
        sideHighPass.reset()
        exciterLp.forEach { it.reset() }
        exciterDcState.fill(0f)
        preAmp.forEach { it.reset() }
        limiter.reset()
        reverb.reset()
        chorus.reset()
        clarity.reset()
        crossfeed.reset()
    }

    override fun onReset() {
        onFlush()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        syncFromController()

        val output = replaceOutputBuffer(remaining)
        if (bypass || channelCount <= 0 || channelCount > CHANNELS_MAX) {
            output.put(inputBuffer)
            output.flip()
            sampleSpectrumIfNeeded(output, encoding == C.ENCODING_PCM_FLOAT, remaining)
            return
        }

        val startPos = inputBuffer.position()
        try {
            val inputSamples = remaining / bytesPerSample()
            val frames = inputSamples / channelCount
            if (channelCount == 2) {
                for (f in 0 until frames) {
                    if (f and 15 == 0) {
                        stepParameterSmoothing()
                    }
                    var left = readSample(inputBuffer, f * 2)
                    var right = readSample(inputBuffer, f * 2 + 1)

                    left = preAmp[0].process(left)
                    right = preAmp[1].process(right)

                    if (appliedBassBoost > 0.5f) {
                        val excMix = ((appliedBassBoost - 150f) / 850f).coerceIn(0f, 1f) * 0.08f
                        if (excMix > 0.001f) {
                            val subL = exciterLp[0].process(left)
                            val subR = exciterLp[1].process(right)
                            val rawHarmL = subL * subL * 1.4f - abs(subL) * 0.35f
                            val rawHarmR = subR * subR * 1.4f - abs(subR) * 0.35f
                            // 1-pole DC blocker prevents even-order harmonics from shifting DC bias
                            exciterDcState[0] += 0.005f * (rawHarmL - exciterDcState[0])
                            exciterDcState[1] += 0.005f * (rawHarmR - exciterDcState[1])
                            left += (rawHarmL - exciterDcState[0]) * excMix
                            right += (rawHarmR - exciterDcState[1]) * excMix
                        }
                        left = bassBoostFilter[0].process(left)
                        right = bassBoostFilter[1].process(right)
                        if (appliedBassBoost > 300f) {
                            left = deMudFilter[0].process(left)
                            right = deMudFilter[1].process(right)
                        }
                    }

                    val bandFilters = filters
                    for (band in bandFilters.indices) {
                        left = bandFilters[band][0].process(left)
                        right = bandFilters[band][1].process(right)
                    }

                    if (appliedVirtualizer > 0.5f) {
                        // Bass Mono-Maker: lock frequencies below ~140 Hz to mono while widening
                        // upper frequencies cleanly like door tweeters and cabin surrounds.
                        val widthFactor = 1.0f + (appliedVirtualizer / 1000f) * 1.5f
                        val mid = (left + right) * 0.5f
                        val rawSide = (left - right) * 0.5f
                        val highSide = sideHighPass.process(rawSide)
                        val widenedSide = highSide * widthFactor
                        left = mid + widenedSide
                        right = mid - widenedSide
                    }

                    if (clarity.strength > 0) {
                        left = clarity.process(left, 0)
                        right = clarity.process(right, 1)
                    }

                    if (chorus.strength > 0) {
                        chorus.process(left, right)
                        left = chorus.outLeft
                        right = chorus.outRight
                    }

                    if (reverb.strength > 0) {
                        reverb.process(left, right)
                        left = reverb.outLeft
                        right = reverb.outRight
                    }

                    if (crossfeed.enabled) {
                        crossfeed.process(left, right)
                        left = crossfeed.outLeft
                        right = crossfeed.outRight
                    }

                    val gain = limiter.computeStereoGain(left, right)
                    left *= gain
                    right *= gain

                    writeSample(output, left)
                    writeSample(output, right)
                }
            } else {
                // Mono / non-stereo path: applies all mono-compatible DSP stages.
                // Stereo-only effects (virtualizer, crossfeed) require 2 channels.
                repeat(inputSamples) {
                    if (it and 15 == 0) {
                        stepParameterSmoothing()
                    }
                    val channel = it % channelCount
                    var sample = readSample(inputBuffer, it)

                    sample = preAmp[channel].process(sample)
                    if (appliedBassBoost > 0.5f) {
                        val excMix = ((appliedBassBoost - 150f) / 850f).coerceIn(0f, 1f) * 0.08f
                        if (excMix > 0.001f) {
                            val sub = exciterLp[channel].process(sample)
                            val rawHarm = sub * sub * 1.4f - abs(sub) * 0.35f
                            exciterDcState[channel] += 0.005f * (rawHarm - exciterDcState[channel])
                            sample += (rawHarm - exciterDcState[channel]) * excMix
                        }
                        sample = bassBoostFilter[channel].process(sample)
                        if (appliedBassBoost > 300f) {
                            sample = deMudFilter[channel].process(sample)
                        }
                    }
                    val bandFilters = filters
                    for (band in bandFilters.indices) {
                        sample = bandFilters[band][channel].process(sample)
                    }
                    if (clarity.strength > 0) {
                        sample = clarity.process(sample, channel)
                    }
                    if (chorus.strength > 0) {
                        chorus.process(sample, sample)
                        sample = (chorus.outLeft + chorus.outRight) * 0.5f
                    }
                    if (reverb.strength > 0) {
                        reverb.process(sample, sample)
                        sample = (reverb.outLeft + reverb.outRight) * 0.5f
                    }
                    sample = limiter.process(sample, channel)
                    writeSample(output, sample)
                }
            }
            output.flip()
            sampleSpectrumIfNeeded(output, encoding == C.ENCODING_PCM_FLOAT, remaining)
        } catch (t: Throwable) {
            android.util.Log.w("OtiumAudioProcessor", "DSP processing fallback to passthrough", t)
            inputBuffer.position(startPos)
            output.clear()
            output.put(inputBuffer)
            output.flip()
        }
    }

    private fun rebuildFilters() {
        val q = 1.4f
        sideHighPass.configureHighPass(sampleRateHz, 140f, 0.7071f)
        for (channel in 0 until channelCount) {
            bassBoostFilter[channel].configureLowShelf(
                sampleRateHz = sampleRateHz,
                freqHz = 55f,
                gainDb = 0f,
                slope = 0.8f
            )
            deMudFilter[channel].configurePeaking(
                sampleRateHz = sampleRateHz,
                centreHz = 260f,
                gainDb = 0f,
                q = 1.1f
            )
            exciterLp[channel].configureLowPass(sampleRateHz, 65f, 0.7071f)
        }
        for (band in BAND_FREQUENCIES_HZ.indices) {
            for (channel in 0 until channelCount) {
                filters[band][channel].configurePeaking(
                    sampleRateHz = sampleRateHz,
                    centreHz = BAND_FREQUENCIES_HZ[band],
                    gainDb = 0f,
                    q = q
                )
            }
        }
    }

    /**
     * Copies a single consistent snapshot of UI state into target DSP values.
     * Actual biquad coefficient updates are smoothed in [stepParameterSmoothing]
     * unless [immediate] is true (during initial configuration).
     */
    private fun syncFromController(immediate: Boolean = false) {
        val state = controller.state.value
        if (!immediate && state == lastSyncedState) return
        lastSyncedState = state

        val enabled = state.isEnabled
        targetPreAmpDb = state.effectivePreAmpDb
        targetBassBoost = if (enabled) state.bassBoostStrength.toFloat() else 0f
        targetVirtualizer = if (enabled) state.virtualizerStrength.toFloat() else 0f

        val levels = state.bands
        for (band in BAND_FREQUENCIES_HZ.indices) {
            targetGains[band] = if (enabled) levels.getOrNull(band)?.levelDb ?: 0f else 0f
        }

        if (immediate) {
            appliedPreAmpDb = targetPreAmpDb
            appliedBassBoost = targetBassBoost
            appliedVirtualizer = targetVirtualizer
            for (ch in 0 until CHANNELS_MAX) {
                preAmp[ch].configureGain(appliedPreAmpDb)
            }
            val boostDb = (appliedBassBoost / 1000f) * 9.0f
            val deMudDb = if (appliedBassBoost > 300f) -((appliedBassBoost - 300f) / 700f) * 1.4f else 0f
            for (ch in 0 until channelCount) {
                bassBoostFilter[ch].configureLowShelf(sampleRateHz, 55f, boostDb, 0.8f)
                deMudFilter[ch].configurePeaking(sampleRateHz, 260f, deMudDb, 1.1f)
            }
            for (band in BAND_FREQUENCIES_HZ.indices) {
                appliedGains[band] = targetGains[band]
                for (ch in 0 until channelCount) {
                    filters[band][ch].configurePeaking(sampleRateHz, BAND_FREQUENCIES_HZ[band], appliedGains[band], 1.4f)
                }
            }
        }

        reverb.strength = if (enabled) state.reverbStrength else 0
        if (reverb.preset != state.reverbPreset) {
            reverb.preset = state.reverbPreset
        }
        chorus.strength = if (enabled) state.chorusStrength else 0
        clarity.strength = if (enabled) state.clarityStrength else 0

        // Limiting is needed when something in the chain adds gain or effects.
        val boosting = state.effectivePreAmpDb > 0.05f ||
            levels.any { it.levelDb > 0.05f } ||
            (enabled && state.bassBoostStrength > 0) ||
            (enabled && state.virtualizerStrength > 0) ||
            reverb.strength > 0 ||
            chorus.strength > 0 ||
            clarity.strength > 0 ||
            (enabled && state.isCrossfeedEnabled)

        val hasCut = state.effectivePreAmpDb < -0.05f || levels.any { it.levelDb < -0.05f }
        crossfeed.enabled = enabled && state.isCrossfeedEnabled
        limiter.enabled = enabled && boosting
        bypass = !enabled || (!boosting && !hasCut)
    }

    private fun stepParameterSmoothing() {
        val alpha = (paramSmoothCoeff * 16f).coerceIn(0.02f, 0.5f)

        val preDiff = targetPreAmpDb - appliedPreAmpDb
        if (abs(preDiff) > 0.005f) {
            appliedPreAmpDb += preDiff * alpha
            for (ch in 0 until CHANNELS_MAX) {
                preAmp[ch].configureGain(appliedPreAmpDb)
            }
        } else if (appliedPreAmpDb != targetPreAmpDb) {
            appliedPreAmpDb = targetPreAmpDb
            for (ch in 0 until CHANNELS_MAX) {
                preAmp[ch].configureGain(appliedPreAmpDb)
            }
        }

        val bassDiff = targetBassBoost - appliedBassBoost
        if (abs(bassDiff) > 0.5f) {
            appliedBassBoost += bassDiff * alpha
            val boostDb = (appliedBassBoost / 1000f) * 9.0f
            val deMudDb = if (appliedBassBoost > 300f) -((appliedBassBoost - 300f) / 700f) * 1.4f else 0f
            for (ch in 0 until channelCount) {
                bassBoostFilter[ch].configureLowShelf(sampleRateHz, 55f, boostDb, 0.8f)
                deMudFilter[ch].configurePeaking(sampleRateHz, 260f, deMudDb, 1.1f)
            }
        } else if (appliedBassBoost != targetBassBoost) {
            appliedBassBoost = targetBassBoost
            val boostDb = (appliedBassBoost / 1000f) * 9.0f
            val deMudDb = if (appliedBassBoost > 300f) -((appliedBassBoost - 300f) / 700f) * 1.4f else 0f
            for (ch in 0 until channelCount) {
                bassBoostFilter[ch].configureLowShelf(sampleRateHz, 55f, boostDb, 0.8f)
                deMudFilter[ch].configurePeaking(sampleRateHz, 260f, deMudDb, 1.1f)
            }
        }

        val virtDiff = targetVirtualizer - appliedVirtualizer
        appliedVirtualizer = if (abs(virtDiff) > 0.5f) appliedVirtualizer + virtDiff * alpha else targetVirtualizer

        for (band in BAND_FREQUENCIES_HZ.indices) {
            val diff = targetGains[band] - appliedGains[band]
            if (abs(diff) > 0.01f) {
                appliedGains[band] += diff * alpha
                for (ch in 0 until channelCount) {
                    filters[band][ch].configurePeaking(sampleRateHz, BAND_FREQUENCIES_HZ[band], appliedGains[band], 1.4f)
                }
            } else if (appliedGains[band] != targetGains[band]) {
                appliedGains[band] = targetGains[band]
                for (ch in 0 until channelCount) {
                    filters[band][ch].configurePeaking(sampleRateHz, BAND_FREQUENCIES_HZ[band], appliedGains[band], 1.4f)
                }
            }
        }
    }

    private fun bytesPerSample(): Int =
        if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2

    private fun readSample(buffer: ByteBuffer, @Suppress("UNUSED_PARAMETER") index: Int): Float =
        if (encoding == C.ENCODING_PCM_FLOAT) {
            buffer.float.coerceIn(-1f, 1f)
        } else {
            buffer.short.toFloat() / 32_768f
        }

    private fun writeSample(buffer: ByteBuffer, value: Float) {
        val soft = softClip(value)
        if (encoding == C.ENCODING_PCM_FLOAT) {
            buffer.putFloat(soft)
        } else {
            buffer.putShort((soft * 32_767f).toInt().toShort())
        }
    }

    private fun softClip(value: Float): Float {
        val a = abs(value)
        if (a <= SOFT_CLIP_KNEE) return value
        // Fast Float-only C1-continuous soft saturator (zero Double conversion on audio thread)
        val excess = (a - SOFT_CLIP_KNEE) / (1f - SOFT_CLIP_KNEE)
        val compressed = SOFT_CLIP_KNEE + (1f - SOFT_CLIP_KNEE) * (excess / (1f + excess))
        return if (value >= 0f) compressed else -compressed
    }

    /**
     * Feed forward peak limiter. Two milliseconds of attack keeps transients from slipping
     * through, and a hundred milliseconds of release avoids audible pumping. Stereo channels
     * share linked peak detection to preserve stereo balance; [softClip] acts as the final
     * safety net for inter-sample peaks.
     */
    internal class PeakLimiter {
        var enabled = true

        private var attackCoefficient = 0f
        private var releaseCoefficient = 0f
        private var sampleRate = 0
        private var stereoGain = 1f
        private val channelGain = FloatArray(CHANNELS_MAX) { 1f }

        fun configure(sampleRateHz: Int) {
            if (sampleRateHz == sampleRate) return
            sampleRate = sampleRateHz
            attackCoefficient = exp(-1.0 / (0.002 * sampleRate)).toFloat()
            releaseCoefficient = exp(-1.0 / (0.100 * sampleRate)).toFloat()
        }

        fun computeStereoGain(left: Float, right: Float): Float {
            if (!enabled) {
                stereoGain = 1f
                return 1f
            }
            val magnitude = max(abs(left), abs(right))
            val desired = if (magnitude > THRESHOLD) THRESHOLD / magnitude else 1f
            val smoothed = if (desired < stereoGain) {
                attackCoefficient * (stereoGain - desired) + desired
            } else {
                releaseCoefficient * (stereoGain - desired) + desired
            }
            stereoGain = smoothed
            return smoothed
        }

        fun process(sample: Float, channel: Int): Float {
            if (!enabled) {
                channelGain[channel] = 1f
                return sample
            }

            val magnitude = abs(sample)
            val desired = if (magnitude > THRESHOLD) THRESHOLD / magnitude else 1f

            val current = channelGain[channel]
            val smoothed = if (desired < current) {
                attackCoefficient * (current - desired) + desired
            } else {
                releaseCoefficient * (current - desired) + desired
            }
            channelGain[channel] = smoothed
            return sample * smoothed
        }

        fun reset() {
            stereoGain = 1f
            channelGain.fill(1f)
        }

        private companion object {
            const val THRESHOLD = 0.985f
        }
    }

    private fun sampleSpectrumIfNeeded(buffer: ByteBuffer, isFloat: Boolean, byteLength: Int) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastSpectrumTimeMs < 16L) return
        lastSpectrumTimeMs = now
        VisualizerBridge.postSamples(buffer, isFloat, byteLength, channelCount, sampleRateHz)
    }

    companion object {
        /** Octave spaced, matching the ten sliders in the sheet. */
        val BAND_FREQUENCIES_HZ = floatArrayOf(
            31f, 62f, 125f, 250f, 500f, 1_000f, 2_000f, 4_000f, 8_000f, 16_000f
        )
        private const val CHANNELS_MAX = 2
        private const val SOFT_CLIP_KNEE = 0.985f
    }
}
