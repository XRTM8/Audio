package com.otium.audio.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import com.otium.audio.data.repository.AudioRepository
import com.otium.audio.playback.EqualizerController
import com.otium.audio.playback.MusicController
import com.otium.audio.playback.SleepTimerController

/**
 * Factory for creating [MusicViewModel] with explicit dependencies and [SavedStateHandle].
 */
class MusicViewModelFactory(
    private val repository: AudioRepository,
    private val musicController: MusicController,
    private val equalizerController: EqualizerController,
    private val sleepTimerController: SleepTimerController,
    private val initialHasPermission: Boolean = false
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        require(modelClass.isAssignableFrom(MusicViewModel::class.java)) {
            "Unknown ViewModel class: ${modelClass.name}"
        }
        return MusicViewModel(
            repository,
            musicController,
            equalizerController,
            sleepTimerController,
            initialHasPermission,
            extras.createSavedStateHandle()
        ) as T
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        MusicViewModel(
            repository,
            musicController,
            equalizerController,
            sleepTimerController,
            initialHasPermission
        ) as T
}
