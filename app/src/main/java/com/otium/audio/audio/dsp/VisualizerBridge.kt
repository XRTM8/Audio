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
 * High-performance, zero-overhead pure-Kotlin visualizer bridge.
 * Dispatches real-time 16-band Goertzel spectrum magnitudes and peak/RMS levels
 * to UI visualizer widgets without blocking the real-time audio thread.
 */
object VisualizerBridge {
    data class PeakRmsLevels(
        val peakLeft: Float,
        val peakRight: Float,
        val rmsLeft: Float,
        val rmsRight: Float
    )

    private val BAND_CENTERS_HZ = floatArrayOf(
        32f, 48f, 70f, 100f, 150f, 220f, 330f, 500f,
        750f, 1100f, 1600f, 2400f, 3600f, 5400f, 8000f, 12000f
    )

    private val emptyBands = FloatArray(16)
    private val _spectrumBands = MutableStateFlow(emptyBands)
    val spectrumBands: StateFlow<FloatArray> = _spectrumBands.asStateFlow()

    private val _averageEnergy = MutableStateFlow(0f)
    val averageEnergy: StateFlow<Float> = _averageEnergy.asStateFlow()

    private val defaultLevels = PeakRmsLevels(0f, 0f, 0f, 0f)
    private val _peakLevels = MutableStateFlow(defaultLevels)
    val peakLevels: StateFlow<PeakRmsLevels> = _peakLevels.asStateFlow()

    var peakLeft: Float = 0f; private set
    var peakRight: Float = 0f; private set
    var rmsLeft: Float = 0f; private set
    var rmsRight: Float = 0f; private set

    /** Controls whether audio samples and spectrum analysis run; false when screen is off or app backgrounded */
    @Volatile var isUiVisible: Boolean = false

    // Double-buffered direct ByteBuffer snapshot for lock-free downmixed spectrum analysis
    private const val SNAPSHOT_SAMPLES = 1024
    private val snapshotBufferA = FloatArray(SNAPSHOT_SAMPLES)
    private val snapshotBufferB = FloatArray(SNAPSHOT_SAMPLES)
    private val pendingRef = AtomicReference(snapshotBufferA)
    private val activeRef = AtomicReference(snapshotBufferB)
    @Volatile private var pendingCount = 0
    @Volatile private var hasPendingSamples = false
    @Volatile private var activeSampleRate = 44_100

    private var workerJob: Job? = null

    /**
     * Called strictly from real-time audio thread.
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

        val target = pendingRef.get()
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

        pendingCount = count
        activeSampleRate = sampleRateHz

        val oldActive = activeRef.getAndSet(target)
        pendingRef.set(oldActive)
        hasPendingSamples = true
    }

    fun startWorker(scope: CoroutineScope) {
        if (workerJob?.isActive == true) return
        workerJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                if (!isUiVisible || !hasPendingSamples) {
                    delay(120L)
                    continue
                }
                delay(16L)
                if (hasPendingSamples && isUiVisible) {
                    hasPendingSamples = false
                    val samples = activeRef.get()
                    val count = pendingCount.coerceIn(0, samples.size)
                    val slice = samples.copyOf(count)
                    val bands = computeSpectrumGoertzel(slice, activeSampleRate)
                    updateBands(bands)
                }
            }
        }
    }

    fun stopWorker() {
        workerJob?.cancel()
        workerJob = null
        reset()
    }

    private fun computeSpectrumGoertzel(samples: FloatArray, sampleRateHz: Int): FloatArray {
        val n = samples.size
        if (n < 32) return FloatArray(16)
        val sr = sampleRateHz.coerceAtLeast(8_000).toFloat()
        val bands = FloatArray(16)
        val norm = 2f / n

        for (b in 0 until 16) {
            val freq = BAND_CENTERS_HZ[b]
            if (freq >= sr * 0.48f) continue
            val omega = (2.0 * PI * freq / sr)
            val coeff = (2.0 * cos(omega)).toFloat()
            var q1 = 0f
            var q2 = 0f
            for (i in 0 until n) {
                val q0 = coeff * q1 - q2 + samples[i]
                q2 = q1
                q1 = q0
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

    fun updatePeakLevels(levels: PeakRmsLevels) {
        peakLeft = levels.peakLeft
        peakRight = levels.peakRight
        rmsLeft = levels.rmsLeft
        rmsRight = levels.rmsRight
        _peakLevels.value = levels
    }

    fun updatePeakLevelsDirect(levels: FloatArray) {
        if (levels.size >= 4) {
            peakLeft = levels[0]
            peakRight = levels[1]
            rmsLeft = levels[2]
            rmsRight = levels[3]
            _peakLevels.value = PeakRmsLevels(levels[0], levels[1], levels[2], levels[3])
        }
    }

    fun reset() {
        _spectrumBands.value = emptyBands
        _averageEnergy.value = 0f
        peakLeft = 0f
        peakRight = 0f
        rmsLeft = 0f
        rmsRight = 0f
        _peakLevels.value = defaultLevels
    }
}
