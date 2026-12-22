package com.otium.audio.di

import android.content.Context
import com.otium.audio.data.local.OtiumDatabase
import com.otium.audio.data.repository.AudioRepository
import com.otium.audio.data.repository.AudioRepositoryImpl
import com.otium.audio.playback.EqualizerController
import com.otium.audio.playback.MusicController
import com.otium.audio.playback.PlaybackGainCoordinator
import com.otium.audio.playback.SleepTimerController
import kotlinx.coroutines.CoroutineScope

/**
 * Lightweight manual dependency container (no Hilt/Koin overhead).
 * Centralizes creation of application-scoped singletons so tests and
 * services depend on clear interfaces rather than scattered lazy fields.
 */
class AppContainer(
    context: Context,
    applicationScope: CoroutineScope
) {
    private val appContext = context.applicationContext

    val database: OtiumDatabase by lazy {
        OtiumDatabase.getInstance(appContext)
    }

    val repository: AudioRepository by lazy {
        AudioRepositoryImpl(
            context = appContext,
            audioDao = database.audioDao()
        )
    }

    val gainCoordinator: PlaybackGainCoordinator by lazy {
        PlaybackGainCoordinator()
    }

    val musicController: MusicController by lazy {
        MusicController(
            context = appContext,
            coroutineScope = applicationScope,
            gainCoordinator = gainCoordinator
        )
    }

    val equalizerController: EqualizerController by lazy {
        EqualizerController(appContext)
    }

    val sleepTimerController: SleepTimerController by lazy {
        SleepTimerController(
            coroutineScope = applicationScope,
            onTimerFinished = {
                if (musicController.playbackState.value.isPlaying) {
                    musicController.togglePlayPause()
                }
            },
            onVolumeChange = { volume ->
                gainCoordinator.setSleepTimerFactor(volume)
            }
        )
    }
}
