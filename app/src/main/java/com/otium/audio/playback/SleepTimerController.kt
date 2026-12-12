package com.otium.audio.playback

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

data class SleepTimerState(
    val isActive: Boolean = false,
    val remainingSeconds: Long = 0L,
    val isEndOfTrack: Boolean = false
) {
    val formattedRemainingTime: String
        get() {
            val minutes = remainingSeconds / 60
            val seconds = remainingSeconds % 60
            return String.format(java.util.Locale.getDefault(), "%02d:%02d", minutes, seconds)
        }
}

class SleepTimerController(
    private val coroutineScope: CoroutineScope,
    private val onTimerFinished: suspend () -> Unit,
    private val onVolumeChange: (Float) -> Unit,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main
) {
    private var timerJob: Job? = null
    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()
    private val remainingAtomic = AtomicLong(0L)

    fun startTimer(minutes: Int) {
        cancelTimer()
        if (minutes <= 0) return
        val totalSeconds = minutes * 60L
        remainingAtomic.set(totalSeconds)
        _state.value = SleepTimerState(isActive = true, remainingSeconds = totalSeconds, isEndOfTrack = false)

        timerJob = coroutineScope.launch(dispatcher) {
            while (isActive) {
                delay(1000L)
                val updatedSec = remainingAtomic.decrementAndGet().coerceAtLeast(0L)

                if (updatedSec <= 0L) {
                    _state.update { it.copy(remainingSeconds = 0L) }
                    break
                }

                // Smooth 30-second acoustic fade-out before stopping
                if (updatedSec <= 30) {
                    val fadeRatio = (updatedSec.toFloat() / 30f).coerceIn(0f, 1f)
                    onVolumeChange(fadeRatio)
                } else {
                    onVolumeChange(1.0f)
                }

                _state.update { it.copy(remainingSeconds = updatedSec) }
            }

            if (isActive) {
                onTimerFinished()
                delay(250L)
                onVolumeChange(1.0f)
                _state.value = SleepTimerState()
            }
        }
    }

    fun startEndOfTrackTimer() {
        cancelTimer()
        _state.value = SleepTimerState(isActive = true, remainingSeconds = 0L, isEndOfTrack = true)
    }

    fun addMinutes(minutes: Int) {
        if (!_state.value.isActive || _state.value.isEndOfTrack || minutes == 0) return
        val additionalSeconds = minutes * 60L
        val updated = remainingAtomic.addAndGet(additionalSeconds).coerceAtLeast(1L)
        remainingAtomic.set(updated)
        if (updated > 30L) {
            onVolumeChange(1.0f)
        }
        _state.update { it.copy(remainingSeconds = updated) }
    }

    fun onTrackEnded() {
        if (_state.value.isEndOfTrack) {
            coroutineScope.launch(dispatcher) {
                onTimerFinished()
                cancelTimer()
            }
        }
    }

    fun cancelTimer() {
        timerJob?.cancel()
        timerJob = null
        remainingAtomic.set(0L)
        onVolumeChange(1.0f)
        _state.value = SleepTimerState()
    }
}
