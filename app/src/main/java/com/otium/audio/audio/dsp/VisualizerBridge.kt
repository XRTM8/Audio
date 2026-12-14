package com.otium.audio.audio.dsp

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Lock-free, zero-allocation pure-Kotlin visualizer bridge.
 * Dispatches real-time 16-band Hann-windowed Goertzel spectrum magnitudes
 * to UI visualizer widgets without blocking the real-time audio thread.
 */
object VisualizerBridge {

    private val BAND_CENTERS_HZ = floatArrayOf(
        32f, 48f, 70f, 100f, 150f, 220f, 330f, 500f,
        750f, 1100f, 1600f, 2400f, 3600f, 5400f, 8000f, 12000f
    )

    private val emptyBands = FloatArray(16)
    private val _spectrumBands = MutableStateFlow(emptyBands)
    val spectrumBands: StateFlow<FloatArray> = _spectrumBands.asStateFlow()

    private val _averageEnergy = MutableStateFlow(0f)
    val averageEnergy: StateFlow<Float> = _averageEnergy.asStateFlow()

    /** Controls whether audio samples and spectrum analysis run; false when screen is off or app backgrounded */
    @Volatile var isUiVisible: Boolean = false

    private const val SNAPSHOT_SAMPLES = 2048

    private class SnapshotSlot {
        val samples = FloatArray(SNAPSHOT_SAMPLES)
        var count: Int = 0
        var sampleRateHz: Int = 44_100
    }

    // Triple-buffer: audio thread owns writeSlot, worker owns readSlot, readySlot is exchanged atomically.
    private var writeSlot = SnapshotSlot()
    private var readSlot = SnapshotSlot()
    private val readySlot = AtomicReference(SnapshotSlot())

    private var workerJob: Job? = null

    private val hannWindow = FloatArray(SNAPSHOT_SAMPLES) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (SNAPSHOT_SAMPLES - 1)))).toFloat()
    }

    /**
     * Called strictly from the real-time audio thread.
     * Downmixes interleaved channels cleanly to mono without heap allocations.
     */
    fun postSamples(
        buffer: ByteBuffer,
        isFloat: Boolean,
        byteLength: Int,
        channels: Int = 2,
        sampleRateHz: Int = 44_100
    ) {
        if (!isUiVisible) return
        val ch = channels.coerceAtLeast(1)
        val bytesPerSample = if (isFloat) 4 else 2
        val totalFrames = byteLength / (bytesPerSample * ch)
        val count = totalFrames.coerceAtMost(SNAPSHOT_SAMPLES)
        if (count < 32) return

        val slot = writeSlot
        val target = slot.samples
        val origPos = buffer.position()
        if (ch == 2) {
            if (isFloat) {
                for (i in 0 until count) {
                    val base = origPos + i * 8
                    target[i] = (buffer.getFloat(base) + buffer.getFloat(base + 4)) * 0.5f
                }
            } else {
                for (i in 0 until count) {
                    val base = origPos + i * 4
                    target[i] = (buffer.getShort(base) + buffer.getShort(base + 2)) / 65536.0f
                }
            }
        } else {
            val invCh = 1.0f / ch
            if (isFloat) {
                for (i in 0 until count) {
                    var sum = 0f
                    val frameBase = origPos + i * ch * 4
                    for (c in 0 until ch) {
                        sum += buffer.getFloat(frameBase + c * 4)
                    }
                    target[i] = sum * invCh
                }
            } else {
                for (i in 0 until count) {
                    var sum = 0f
                    val frameBase = origPos + i * ch * 2
                    for (c in 0 until ch) {
                        sum += buffer.getShort(frameBase + c * 2) / 32768.0f
                    }
                    target[i] = sum * invCh
                }
            }
        }

        slot.count = count
        slot.sampleRateHz = sampleRateHz
        writeSlot = readySlot.getAndSet(slot)
    }

    fun startWorker(scope: CoroutineScope) {
        if (workerJob?.isActive == true) return
        workerJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                if (!isUiVisible) {
                    delay(120L)
                    continue
                }
                val slot = readySlot.getAndSet(readSlot)
                if (slot.count < 32) {
                    readSlot = slot
                    delay(16L)
                    continue
                }
                val bands = computeSpectrumGoertzel(slot.samples, slot.count, slot.sampleRateHz)
                slot.count = 0
                readSlot = slot
                updateBands(bands)
                delay(16L)
            }
        }
    }

    fun stopWorker() {
        workerJob?.cancel()
        workerJob = null
        reset()
    }

    internal fun computeSpectrumGoertzel(
        samples: FloatArray,
        sampleCount: Int = samples.size,
        sampleRateHz: Int = 44_100
    ): FloatArray {
        val n = sampleCount.coerceAtMost(samples.size)
        if (n < 32) return FloatArray(16)
        val sr = sampleRateHz.coerceAtLeast(8_000).toFloat()
        val bands = FloatArray(16)
        // Compensate for Hann window coherent gain (~0.5)
        val norm = 4f / n

        for (b in 0 until 16) {
            val freq = BAND_CENTERS_HZ[b]
            if (freq >= sr * 0.48f) continue
            val omega = (2.0 * PI * freq / sr)
            val coeff = (2.0 * cos(omega)).toFloat()
            var q1 = 0f
            var q2 = 0f
            if (n == SNAPSHOT_SAMPLES) {
                for (i in 0 until n) {
                    val windowed = samples[i] * hannWindow[i]
                    val q0 = coeff * q1 - q2 + windowed
                    q2 = q1
                    q1 = q0
                }
            } else {
                val step = (2.0 * PI) / (n - 1)
                for (i in 0 until n) {
                    val w = (0.5 * (1.0 - cos(step * i))).toFloat()
                    val q0 = coeff * q1 - q2 + samples[i] * w
                    q2 = q1
                    q1 = q0
                }
            }
            val magSq = (q1 * q1 + q2 * q2 - q1 * q2 * coeff).coerceAtLeast(0f)
            val mag = sqrt(magSq) * norm
            bands[b] = (mag * 3.2f).coerceIn(0f, 1f)
        }
        return bands
    }

    fun updateBands(bands: FloatArray) {
        _spectrumBands.value = bands
        var sum = 0f
        for (i in bands.indices) {
            sum += bands[i]
        }
        _averageEnergy.value = (sum / bands.size.coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    fun reset() {
        _spectrumBands.value = emptyBands
        _averageEnergy.value = 0f
    }
}
