package com.otium.audio.playback

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Immutable
data class EqualizerBand(
    val bandIndex: Short,
    val centerFreqHz: Int,
    val levelDb: Float, // in dB (-15dB to +15dB)
    val minDb: Float = -15f,
    val maxDb: Float = 15f
)

// 10-Band Audiophile reference frequencies (Poweramp & studio hardware standard)
private val DEFAULT_10_BANDS = listOf(
    EqualizerBand(0, 31, 0f, -15f, 15f),
    EqualizerBand(1, 62, 0f, -15f, 15f),
    EqualizerBand(2, 125, 0f, -15f, 15f),
    EqualizerBand(3, 250, 0f, -15f, 15f),
    EqualizerBand(4, 500, 0f, -15f, 15f),
    EqualizerBand(5, 1000, 0f, -15f, 15f),
    EqualizerBand(6, 2000, 0f, -15f, 15f),
    EqualizerBand(7, 4000, 0f, -15f, 15f),
    EqualizerBand(8, 8000, 0f, -15f, 15f),
    EqualizerBand(9, 16000, 0f, -15f, 15f)
)

@Immutable
data class EqualizerState(
    val isEnabled: Boolean = true,
    val isBound: Boolean = false,
    val isAutoPreAmpEnabled: Boolean = true,
    val isLoudnessNormalizationEnabled: Boolean = false,
    val trackReplayGainDb: Float = 0f,
    val deviceLabel: String = "",
    val preAmpDb: Float = 0f, // -10dB to +10dB Pre-Amp gain
    val bands: List<EqualizerBand> = DEFAULT_10_BANDS,
    val bassBoostStrength: Int = 0, // 0 to 1000
    val virtualizerStrength: Int = 0, // 0 to 1000
    val reverbStrength: Int = 0, // 0 to 100
    val reverbPreset: String = "Studio", // "Studio", "Room", "Hall", "Plate"
    val chorusStrength: Int = 0, // 0 to 100
    val clarityStrength: Int = 0, // 0 to 100
    val isCrossfeedEnabled: Boolean = false,
    val currentPreset: String = "Flat",
    val presets: List<String> = listOf(
        "Flat",
        "Warm",
        "Bass",
        "Vocal",
        "Bright",
        "Loudness",
        "Custom"
    )
) {
    /**
     * Audiophile dynamic headroom calculation (Poweramp reference).
     * Combines user pre-amp, ReplayGain loudness normalization (when enabled),
     * and Auto-Headroom attenuation to guarantee 0 dBFS ceiling.
     */
    val effectivePreAmpDb: Float
        get() {
            val replayGain = if (isLoudnessNormalizationEnabled) {
                trackReplayGainDb.coerceIn(-18f, 6f)
            } else {
                0f
            }
            val basePreAmp = preAmpDb + replayGain
            if (!isEnabled || !isAutoPreAmpEnabled) {
                return basePreAmp.coerceIn(-24f, 10f)
            }
            val maxBandGain = bands.maxOfOrNull { it.levelDb } ?: 0f
            val bassDb = (bassBoostStrength / 1000f) * 9.0f
            // Conservative dynamic headroom allowance for additive DSP effects
            val effectsHeadroomDb =
                (clarityStrength / 100f) * 1.5f +
                (reverbStrength / 100f) * 1.2f +
                (chorusStrength / 100f) * 0.8f
            val maxGain = maxOf(0f, maxBandGain, bassDb) + effectsHeadroomDb
            return if (maxGain > 0f) {
                (basePreAmp - maxGain).coerceIn(-24f, 10f)
            } else {
                basePreAmp.coerceIn(-24f, 10f)
            }
        }
}

/**
 * Owns DSP state and per-output-device profiles.
 * All audio shaping runs inside OtiumAudioProcessor (Pure Kotlin DSP), eliminating
 * double-processing against Android system AudioEffects.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class EqualizerController(
    private val context: Context,
    private val store: EqProfileStore = EqProfileStore(context)
) {
    private val persistence = PlaybackPersistence(context)
    private var lastAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    private val _state = MutableStateFlow(
        (store.load(OutputDevice.detect(context).key)?.let { saved ->
            EqualizerState(
                isEnabled = saved.enabled,
                isAutoPreAmpEnabled = saved.isAutoPreAmp,
                isLoudnessNormalizationEnabled = persistence.isLoudnessNormalizationEnabled(),
                preAmpDb = saved.preAmpDb,
                bassBoostStrength = saved.bassBoost,
                virtualizerStrength = saved.virtualizer,
                reverbStrength = saved.reverb,
                reverbPreset = saved.reverbPreset,
                chorusStrength = saved.chorus,
                clarityStrength = saved.clarity,
                isCrossfeedEnabled = saved.isCrossfeed,
                currentPreset = saved.preset ?: "Custom",
                bands = DEFAULT_10_BANDS.mapIndexed { index, band ->
                    band.copy(levelDb = saved.bandLevels.getOrElse(index) { band.levelDb })
                }
            )
        } ?: EqualizerState(
            isLoudnessNormalizationEnabled = persistence.isLoudnessNormalizationEnabled()
        ))
    )
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    private var currentDevice: OutputDevice = OutputDevice.detect(context)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = reapply()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = reapply()
    }

    init {
        audioManager?.registerAudioDeviceCallback(deviceCallback, null)
        _state.update { it.copy(deviceLabel = currentDevice.label(context)) }
    }

    private fun reapply() {
        val detected = OutputDevice.detect(context)
        if (detected == currentDevice) {
            _state.update { it.copy(deviceLabel = detected.label(context)) }
            return
        }
        currentDevice = detected
        val saved = store.load(detected.key)
        _state.update { previous ->
            val bands = if (saved == null) {
                DEFAULT_10_BANDS
            } else {
                DEFAULT_10_BANDS.mapIndexed { index, band ->
                    band.copy(levelDb = saved.bandLevels.getOrElse(index) { band.levelDb })
                }
            }
            previous.copy(
                isEnabled = saved?.enabled ?: previous.isEnabled,
                deviceLabel = detected.label(context),
                bands = bands,
                preAmpDb = saved?.preAmpDb ?: 0f,
                isAutoPreAmpEnabled = saved?.isAutoPreAmp ?: true,
                bassBoostStrength = saved?.bassBoost ?: 0,
                virtualizerStrength = saved?.virtualizer ?: 0,
                reverbStrength = saved?.reverb ?: 0,
                reverbPreset = saved?.reverbPreset ?: "Studio",
                chorusStrength = saved?.chorus ?: 0,
                clarityStrength = saved?.clarity ?: 0,
                isCrossfeedEnabled = saved?.isCrossfeed ?: false,
                currentPreset = saved?.preset ?: "Flat"
            )
        }
    }

    fun bindAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == C.AUDIO_SESSION_ID_UNSET) {
            Log.w("EqualizerController", "Invalid audioSessionId: $audioSessionId")
            return
        }
        lastAudioSessionId = audioSessionId
        _state.update { it.copy(isBound = true) }
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(isEnabled = enabled) }
        store.save(currentDevice.key, _state.value, force = true)
    }

    fun setPreAmpGain(gainDb: Float) {
        val safeGain = gainDb.coerceIn(-10f, 10f)
        _state.update { it.copy(preAmpDb = safeGain) }
        store.save(currentDevice.key, _state.value)
    }

    fun setAutoPreAmp(enabled: Boolean) {
        _state.update { it.copy(isAutoPreAmpEnabled = enabled) }
        store.save(currentDevice.key, _state.value, force = true)
    }

    fun setLoudnessNormalization(enabled: Boolean) {
        persistence.saveLoudnessNormalization(enabled)
        _state.update { it.copy(isLoudnessNormalizationEnabled = enabled) }
    }

    fun setTrackReplayGainDb(gainDb: Float) {
        _state.update { it.copy(trackReplayGainDb = gainDb.coerceIn(-18f, 6f)) }
    }

    fun setBandLevel(bandIndex: Short, levelDb: Float) {
        if (!_state.value.isEnabled) {
            setEnabled(true)
        }
        _state.update { currentState ->
            val updatedBands = currentState.bands.map { band ->
                if (band.bandIndex == bandIndex) band.copy(levelDb = levelDb) else band
            }
            currentState.copy(bands = updatedBands, currentPreset = "Custom")
        }
        store.save(currentDevice.key, _state.value)
    }

    fun setBassBoost(strength: Int) {
        val safeStrength = strength.coerceIn(0, 1000)
        if (safeStrength > 0 && !_state.value.isEnabled) {
            setEnabled(true)
        }
        _state.update { it.copy(bassBoostStrength = safeStrength) }
        store.save(currentDevice.key, _state.value)
    }

    fun setVirtualizer(strength: Int) {
        val safeStrength = strength.coerceIn(0, 1000)
        if (safeStrength > 0 && !_state.value.isEnabled) {
            setEnabled(true)
        }
        _state.update { it.copy(virtualizerStrength = safeStrength) }
        store.save(currentDevice.key, _state.value)
    }

    fun applyPreset(presetName: String) {
        if (!_state.value.isEnabled) {
            setEnabled(true)
        }
        val bands = _state.value.bands
        val target10Levels = when (presetName) {
            "Flat" -> listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
            "Warm" -> listOf(2.5f, 2.0f, 1.0f, 0.0f, -0.5f, -0.5f, 0.0f, 0.5f, 1.0f, 1.5f)
            "Bass" -> listOf(3.5f, 3.0f, 1.5f, 0.0f, -0.5f, -0.5f, 0.0f, 0.0f, 0.0f, 0.0f)
            "Vocal" -> listOf(-1.0f, -0.5f, 0.0f, 1.0f, 2.5f, 3.0f, 2.0f, 1.0f, 0.0f, -0.5f)
            "Bright" -> listOf(0.0f, 0.0f, 0.0f, -0.5f, 0.0f, 0.5f, 1.0f, 2.5f, 3.0f, 3.0f)
            "Loudness" -> listOf(3.0f, 2.5f, 1.0f, 0.0f, -1.0f, -1.0f, 0.0f, 1.5f, 2.5f, 2.5f)
            else -> return
        }

        val updatedBands = bands.mapIndexed { index, band ->
            val level = if (bands.size == 10) {
                target10Levels.getOrElse(index) { 0f }
            } else {
                val ratio = if (bands.size > 1) index.toFloat() / (bands.size - 1) else 0f
                val targetIndex = (ratio * (target10Levels.size - 1)).toInt()
                target10Levels.getOrElse(targetIndex) { 0f }
            }
            band.copy(levelDb = level)
        }

        _state.update { it.copy(bands = updatedBands, currentPreset = presetName) }
        store.save(currentDevice.key, _state.value, force = true)
    }

    fun setReverb(strength: Int, preset: String? = null) {
        val safeStrength = strength.coerceIn(0, 100)
        _state.update {
            it.copy(
                reverbStrength = safeStrength,
                reverbPreset = preset ?: it.reverbPreset
            )
        }
        store.save(currentDevice.key, _state.value)
    }

    fun setReverbPreset(preset: String) {
        _state.update { it.copy(reverbPreset = preset) }
        store.save(currentDevice.key, _state.value, force = true)
    }

    fun setChorus(strength: Int) {
        val safeStrength = strength.coerceIn(0, 100)
        _state.update { it.copy(chorusStrength = safeStrength) }
        store.save(currentDevice.key, _state.value)
    }

    fun setClarity(strength: Int) {
        val safeStrength = strength.coerceIn(0, 100)
        _state.update { it.copy(clarityStrength = safeStrength) }
        store.save(currentDevice.key, _state.value)
    }

    fun setCrossfeed(enabled: Boolean) {
        _state.update { it.copy(isCrossfeedEnabled = enabled) }
        store.save(currentDevice.key, _state.value, force = true)
    }

    fun release() {
        runCatching { audioManager?.unregisterAudioDeviceCallback(deviceCallback) }
        _state.update { it.copy(isBound = false) }
    }
}
