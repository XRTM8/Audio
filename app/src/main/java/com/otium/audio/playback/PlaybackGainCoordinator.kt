package com.otium.audio.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Single source of truth for ExoPlayer's output volume multiplier.
 *
 * Crossfade, Play/Pause micro-fades, and the Sleep Timer fade-out used to write
 * `player.volume` independently and clobber each other. Multiplying their factors
 * here guarantees smooth, composable volume transitions without sudden jumps.
 */
class PlaybackGainCoordinator {

    private val lock = Any()
    private var crossfadeFactor: Float = 1f
    private var transportFadeFactor: Float = 1f
    private var sleepTimerFactor: Float = 1f

    private val _effectiveGain = MutableStateFlow(1f)
    val effectiveGain: StateFlow<Float> = _effectiveGain.asStateFlow()

    fun setCrossfadeFactor(factor: Float) = update {
        crossfadeFactor = factor.coerceIn(0f, 1f)
    }

    fun setTransportFadeFactor(factor: Float) = update {
        transportFadeFactor = factor.coerceIn(0f, 1f)
    }

    fun setSleepTimerFactor(factor: Float) = update {
        sleepTimerFactor = factor.coerceIn(0f, 1f)
    }

    fun resetAll() = update {
        crossfadeFactor = 1f
        transportFadeFactor = 1f
        sleepTimerFactor = 1f
    }

    private inline fun update(block: () -> Unit) {
        val next = synchronized(lock) {
            block()
            (crossfadeFactor * transportFadeFactor * sleepTimerFactor).coerceIn(0f, 1f)
        }
        _effectiveGain.update { next }
    }
}
