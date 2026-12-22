package com.otium.audio

import android.app.Application
import android.os.StrictMode
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.otium.audio.data.local.OtiumDatabase
import com.otium.audio.data.repository.AudioRepository
import com.otium.audio.di.AppContainer
import com.otium.audio.playback.EqualizerController
import com.otium.audio.playback.MusicController
import com.otium.audio.playback.PlaybackGainCoordinator
import com.otium.audio.playback.SleepTimerController
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob

class OtiumApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizePercent(0.05)
                    .build()
            }
            .allowHardware(true)
            .crossfade(false)
            .respectCacheHeaders(false)
            .build()
    }

    private val appExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        android.util.Log.e("OtiumApplication", "Unhandled coroutine error in applicationScope", throwable)
    }

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main + appExceptionHandler)

    val container: AppContainer by lazy {
        AppContainer(this, applicationScope)
    }

    val database: OtiumDatabase get() = container.database
    val repository: AudioRepository get() = container.repository
    val gainCoordinator: PlaybackGainCoordinator get() = container.gainCoordinator
    val musicController: MusicController get() = container.musicController
    val equalizerController: EqualizerController get() = container.equalizerController
    val sleepTimerController: SleepTimerController get() = container.sleepTimerController

    override fun onCreate() {
        super.onCreate()

        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectNetwork()
                    .detectCustomSlowCalls()
                    .penaltyLog()
                    .build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .detectActivityLeaks()
                    .penaltyLog()
                    .build()
            )
        }

        // Log uncaught exceptions before delegating to the default platform handler.
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            android.util.Log.e("OtiumApplication", "Uncaught exception in thread ${thread.name}", throwable)
            defaultHandler?.uncaughtException(thread, throwable)
        }

        runCatching {
            musicController.onTrackEnded = { sleepTimerController.onTrackEnded() }
        }
        applicationScope.launch(Dispatchers.IO) {
            runCatching { repository.pruneHistory(HISTORY_RETENTION_DAYS) }
        }
    }

    private companion object {
        const val HISTORY_RETENTION_DAYS = 90
    }
}