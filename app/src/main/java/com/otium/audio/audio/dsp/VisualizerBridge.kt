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

/**
 * High-performance, zero-overhead visualizer bridge.
 * Dispatches real-time FFT spectrum frequency magnitudes computed in Rust
 * to UI visualizer widgets without touching or blocking the real-time audio thread.
 */
object VisualizerBridge {
    private val emptyBands = FloatArray(16)
    private val _spectrumBands = MutableStateFlow(emptyBands)
    val spectrumBands: StateFlow<FloatArray> = _spectrumBands.asStateFlow()

    private val _averageEnergy = MutableStateFlow(0f)
    val averageEnergy: StateFlow<Float> = _averageEnergy.asStateFlow()

    private val defaultLevels = NativeAudioDsp.PeakRmsLevels(0f, 0f, 0f, 0f)
    private val _peakLevels = MutableStateFlow(defaultLevels)
    val peakLevels: StateFlow<NativeAudioDsp.PeakRmsLevels> = _peakLevels.asStateFlow()

    var peakLeft: Float = 0f; private set
    var peakRight: Float = 0f; private set
    var rmsLeft: Float = 0f; private set
    var rmsRight: Float = 0f; private set

    /** Controls whether audio samples and FFT analysis run; false when screen is off or app backgrounded */
    @Volatile var isUiVisible: Boolean = false

    // Double-buffered direct ByteBuffer snapshot for lock-free downmixed spectrum analysis
    private const val SNAPSHOT_SAMPLES = 1024
    private val snapshotBufferA = FloatArray(SNAPSHOT_SAMPLES)
    private val snapshotBufferB = FloatArray(SNAPSHOT_SAMPLES)
    private val pendingRef = AtomicReference(snapshotBufferA)
    private val activeRef = AtomicReference(snapshotBufferB)
    @Volatile private var pendingCount = 0
    @Volatile private var hasPendingSamples = false
    @Volatile private var activeEnginePtr = 0L
    @Volatile private var activeSampleRate = 44_100

    private val scratchPeaks = FloatArray(4)
    private var workerJob: Job? = null

    /**
     * Called strictly from real-time audio thread.
     * Downmixes interleaved channels cleanly to mono without heap allocations.
     */
    fun postSamples(
        buffer: ByteBuffer,
        isFloat: Boolean,
        byteLength: Int,
        enginePtr: Long,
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
        activeEnginePtr = enginePtr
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
                    val count = pendingCount
                    val slice = if (count == samples.size) samples else samples.copyOf(count)
                    val bands = NativeAudioDsp.analyzeSpectrum(slice, 16)
                    if (bands != null) {
                        updateBands(bands)
                    }
                    val enginePtr = activeEnginePtr
                    if (enginePtr != 0L) {
                        if (NativeAudioDsp.readPeakLevelsDirect(enginePtr, scratchPeaks)) {
                            updatePeakLevelsDirect(scratchPeaks)
                        }
                    }
                }
            }
        }
    }

    fun stopWorker() {
        workerJob?.cancel()
        workerJob = null
        reset()
    }

    fun updateBands(bands: FloatArray) {
        _spectrumBands.value = bands
        var sum = 0f
        for (i in bands.indices) {
            sum += bands[i]
        }
        _averageEnergy.value = (sum / bands.size.coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    fun updatePeakLevels(levels: NativeAudioDsp.PeakRmsLevels) {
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
            _peakLevels.value = NativeAudioDsp.PeakRmsLevels(levels[0], levels[1], levels[2], levels[3])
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
