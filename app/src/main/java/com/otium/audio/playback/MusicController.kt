package com.otium.audio.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.otium.audio.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MusicController(
    private val context: Context,
    private val coroutineScope: CoroutineScope,
    private val gainCoordinator: PlaybackGainCoordinator? = null
) {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressTrackingJob: Job? = null
    private var reconnectJob: Job? = null

    private val _playbackState = MutableStateFlow(MusicPlaybackState())
    val playbackState: StateFlow<MusicPlaybackState> = _playbackState.asStateFlow()

    // Position updates four times a second. Keeping it out of MusicPlaybackState means
    // the library screen no longer recomposes on every tick just to move a 2 dp bar.
    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    private var currentPlaylistSongs: List<Song> = emptyList()

    /** Set by the application so the sleep timer can stop at the end of a track. */
    var onTrackEnded: (() -> Unit)? = null

    private val persistence = PlaybackPersistence(context)
    private var fadeJob: Job? = null
    private var queueLoadingJob: Job? = null

    init {
        _playbackState.update {
            it.copy(
                isSkipSilenceEnabled = persistence.isSkipSilenceEnabled(),
                isHiResFloatEnabled = persistence.isHiResFloatOutputEnabled(),
                crossfadeSeconds = persistence.getCrossfadeSeconds(),
                isResumeOnHeadsetConnect = persistence.isResumeOnHeadsetConnectEnabled()
            )
        }
        initializeController()
    }

    private var reconnectAttempts = 0

    private fun scheduleReconnect() {
        if (reconnectAttempts >= 8) return
        reconnectJob?.cancel()
        reconnectJob = coroutineScope.launch(Dispatchers.Main) {
            val backoffMs = (1200L * (1 shl reconnectAttempts.coerceAtMost(4))).coerceAtMost(15_000L)
            reconnectAttempts++
            delay(backoffMs)
            if (mediaController == null && !_playbackState.value.isConnected) {
                initializeController()
            }
        }
    }

    private fun initializeController() {
        try {
            val sessionToken = SessionToken(
                context,
                ComponentName(context, PlaybackService::class.java)
            )
            val controllerListener = object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    _playbackState.update { it.copy(isConnected = false) }
                    mediaController = null
                    scheduleReconnect()
                }
            }
            controllerFuture = MediaController.Builder(context, sessionToken)
                .setApplicationLooper(android.os.Looper.getMainLooper())
                .setListener(controllerListener)
                .buildAsync()

            controllerFuture?.addListener({
                try {
                    mediaController = controllerFuture?.get()?.apply {
                        addListener(PlayerListener())
                        syncState()
                    }
                    reconnectAttempts = 0
                    _playbackState.update { it.copy(isConnected = true) }
                } catch (e: Throwable) {
                    _playbackState.update { it.copy(isConnected = false) }
                    scheduleReconnect()
                }
            }, androidx.core.content.ContextCompat.getMainExecutor(context))
        } catch (_: Throwable) {
            _playbackState.update { it.copy(isConnected = false) }
            scheduleReconnect()
        }
    }

    private fun resolveCurrentSong(mediaId: String?): Song? {
        val targetId = mediaId?.toLongOrNull() ?: return null
        val current = _playbackState.value.currentSong
        if (current?.id == targetId) return current

        val controller = mediaController
        if (controller != null) {
            val idx = controller.currentMediaItemIndex
            if (idx in currentPlaylistSongs.indices && currentPlaylistSongs[idx].id == targetId) {
                return currentPlaylistSongs[idx]
            }
        }
        return currentPlaylistSongs.find { it.id == targetId }
    }

    private fun syncState() {
        val controller = mediaController ?: return
        val currentMediaId = controller.currentMediaItem?.mediaId
        val currentSong = resolveCurrentSong(currentMediaId)

        val duration = if (controller.duration > 0) controller.duration else (currentSong?.durationMs ?: 0L)
        _position.value = controller.currentPosition.coerceAtLeast(0L)

        _playbackState.update {
            it.copy(
                currentSong = currentSong ?: it.currentSong,
                isPlaying = controller.isPlaying,
                durationMs = duration,
                repeatMode = controller.repeatMode,
                isShuffleEnabled = controller.shuffleModeEnabled,
                playbackSpeed = controller.playbackParameters.speed,
                queue = currentPlaylistSongs
            )
        }

        if (controller.isPlaying) {
            startProgressTracker()
        } else {
            stopProgressTracker()
            val pos = _position.value
            coroutineScope.launch(Dispatchers.IO) {
                persistence.savePosition(pos)
            }
        }
        persistQueue()
    }

    private var lastPersistedPlaylist: List<Song>? = null
    private var lastPersistedIndex: Int = -1

    private fun persistQueue() {
        val controller = mediaController ?: return
        val currentIndex = controller.currentMediaItemIndex
        val playlist = currentPlaylistSongs
        if (playlist === lastPersistedPlaylist && currentIndex == lastPersistedIndex) return

        if (playlist === lastPersistedPlaylist) {
            lastPersistedIndex = currentIndex
            coroutineScope.launch(Dispatchers.IO) {
                persistence.saveIndex(currentIndex)
            }
            return
        }

        lastPersistedPlaylist = playlist
        lastPersistedIndex = currentIndex
        coroutineScope.launch(Dispatchers.IO) {
            val ids = playlist.map { it.id }
            if (ids.isNotEmpty()) {
                persistence.saveQueue(ids, currentIndex)
            } else {
                persistence.clearQueue()
            }
        }
    }

    fun hasSavedSession(): Boolean = persistence.hasSession()

    /** Rebuilds the last queue from the library, paused where the user left it. */
    fun restoreQueue(library: List<Song>): Boolean = runCatching {
        val controller = mediaController ?: return false
        val byId = library.associateBy { it.id }

        if (controller.mediaItemCount > 0) {
            // Player is already active from background service!
            // Reconstruct in-memory queue so it is never empty on screen
            val session = persistence.load()
            val queue = if (session != null && session.songIds.isNotEmpty()) {
                session.songIds.mapNotNull { byId[it] }
            } else {
                (0 until controller.mediaItemCount).mapNotNull { idx ->
                    val mediaId = controller.getMediaItemAt(idx).mediaId.toLongOrNull()
                    byId[mediaId]
                }
            }
            if (queue.isNotEmpty()) {
                currentPlaylistSongs = queue
                val currentMediaId = controller.currentMediaItem?.mediaId
                val curSong = queue.find { it.id.toString() == currentMediaId }
                _playbackState.update {
                    it.copy(
                        currentSong = curSong ?: it.currentSong,
                        queue = queue
                    )
                }
            }
            return true
        }

        val session = persistence.load() ?: return false
        val queue = session.songIds.mapNotNull { byId[it] }
        if (queue.isEmpty()) {
            persistence.clearQueue()
            return false
        }

        val index = session.index.coerceIn(0, queue.lastIndex)
        val validPosition = session.positionMs.coerceAtLeast(0L)
        currentPlaylistSongs = queue
        queueLoadingJob?.cancel()

        if (queue.size <= IPC_BATCH_SIZE) {
            controller.setMediaItems(queue.map { it.toMediaItem() }, index, validPosition)
        } else {
            val chunks = queue.chunked(IPC_BATCH_SIZE)
            val targetChunk = index / IPC_BATCH_SIZE
            if (targetChunk == 0) {
                controller.setMediaItems(chunks[0].map { it.toMediaItem() }, index, validPosition)
            } else {
                controller.setMediaItems(chunks[0].map { it.toMediaItem() }, 0, 0L)
                for (i in 1..targetChunk) {
                    controller.addMediaItems(chunks[i].map { it.toMediaItem() })
                }
                controller.seekTo(index, validPosition)
            }
            if (targetChunk < chunks.lastIndex) {
                queueLoadingJob = coroutineScope.launch(Dispatchers.Main) {
                    for (i in (targetChunk + 1)..chunks.lastIndex) {
                        if (currentPlaylistSongs !== queue) break
                        controller.addMediaItems(chunks[i].map { it.toMediaItem() })
                    }
                }
            }
        }
        controller.prepare()
        _position.value = validPosition
        _playbackState.update {
            it.copy(currentSong = queue[index], durationMs = queue[index].durationMs, queue = queue)
        }
        true
    }.getOrDefault(false)

    private fun startProgressTracker() {
        progressTrackingJob?.cancel()
        progressTrackingJob = coroutineScope.launch(Dispatchers.Main) {
            while (isActive) {
                val controller = mediaController
                if (controller != null && controller.isPlaying) {
                    _position.value = controller.currentPosition.coerceAtLeast(0L)
                }
                delay(250L)
            }
        }
    }

    private fun stopProgressTracker() {
        progressTrackingJob?.cancel()
        progressTrackingJob = null
    }

    fun playSong(song: Song, playlist: List<Song>, forceRestart: Boolean = false) {
        val controller = mediaController ?: return

        val songIndex = playlist.indexOfFirst { it.id == song.id }
        if (songIndex == -1) return

        val currentMediaId = controller.currentMediaItem?.mediaId
        val isSameSong = (currentMediaId != null && currentMediaId == song.id.toString()) ||
            (_playbackState.value.currentSong?.id == song.id)

        val isEnded = controller.playbackState == Player.STATE_ENDED ||
            (controller.duration > 0 && controller.currentPosition >= controller.duration - 500L)

        if (isSameSong && !forceRestart && !isEnded) {
            if (currentPlaylistSongs.isEmpty() && playlist.isNotEmpty()) {
                currentPlaylistSongs = playlist
            }
            if (!controller.isPlaying) {
                controller.play()
            }
            _playbackState.update {
                it.copy(
                    currentSong = song,
                    isPlaying = true,
                    durationMs = if (controller.duration > 0) controller.duration else song.durationMs,
                    queue = if (it.queue.isEmpty()) playlist else it.queue
                )
            }
            return
        }

        // Fast path: if the requested song is in the already-loaded queue, seek directly without rebuilding the queue
        val isSameQueue = controller.mediaItemCount == playlist.size &&
            (currentPlaylistSongs === playlist || (
                currentPlaylistSongs.size == playlist.size &&
                    currentPlaylistSongs.indices.all { currentPlaylistSongs[it].id == playlist[it].id }
            ))

        if (isSameQueue) {
            currentPlaylistSongs = playlist
            controller.seekTo(songIndex, 0L)
            controller.play()
            _playbackState.update {
                it.copy(
                    currentSong = song,
                    isPlaying = true,
                    durationMs = song.durationMs,
                    queue = playlist
                )
            }
            persistQueue()
            return
        }

        currentPlaylistSongs = playlist
        queueLoadingJob?.cancel()

        if (playlist.size <= IPC_BATCH_SIZE) {
            val mediaItems = playlist.map { it.toMediaItem() }
            controller.setMediaItems(mediaItems, songIndex, 0L)
        } else {
            val chunks = playlist.chunked(IPC_BATCH_SIZE)
            val targetChunk = songIndex / IPC_BATCH_SIZE
            if (targetChunk == 0) {
                controller.setMediaItems(chunks[0].map { it.toMediaItem() }, songIndex, 0L)
            } else {
                controller.setMediaItems(chunks[0].map { it.toMediaItem() }, 0, 0L)
                for (i in 1..targetChunk) {
                    controller.addMediaItems(chunks[i].map { it.toMediaItem() })
                }
                controller.seekTo(songIndex, 0L)
            }
            if (targetChunk < chunks.lastIndex) {
                queueLoadingJob = coroutineScope.launch(Dispatchers.Main) {
                    for (i in (targetChunk + 1)..chunks.lastIndex) {
                        if (currentPlaylistSongs !== playlist) break
                        controller.addMediaItems(chunks[i].map { it.toMediaItem() })
                    }
                }
            }
        }

        controller.prepare()
        controller.play()

        _playbackState.update {
            it.copy(
                currentSong = song,
                isPlaying = true,
                durationMs = song.durationMs,
                queue = playlist
            )
        }
    }

    private fun applyTransportFade(factor: Float) {
        val clamped = factor.coerceIn(0f, 1f)
        if (gainCoordinator != null) {
            gainCoordinator.setTransportFadeFactor(clamped)
        } else {
            mediaController?.volume = clamped
        }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        val willPlay = !controller.isPlaying
        fadeJob?.cancel()

        if (willPlay) {
            _playbackState.update { it.copy(isPlaying = true) }
            applyTransportFade(0.0f)
            controller.play()
            fadeJob = coroutineScope.launch(Dispatchers.Main) {
                val steps = 8
                val stepDelay = 15L // 120ms total
                for (i in 1..steps) {
                    delay(stepDelay)
                    applyTransportFade(i / steps.toFloat())
                }
                applyTransportFade(1.0f)
            }
        } else {
            _playbackState.update { it.copy(isPlaying = false) }
            fadeJob = coroutineScope.launch(Dispatchers.Main) {
                val steps = 8
                val stepDelay = 15L // 120ms total
                val startVol = gainCoordinator?.effectiveGain?.value ?: controller.volume
                for (i in (steps - 1) downTo 0) {
                    delay(stepDelay)
                    applyTransportFade((i / steps.toFloat()) * startVol)
                }
                controller.pause()
                applyTransportFade(1.0f)
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val duration = _playbackState.value.durationMs.coerceAtLeast(0L)
        val clamped = if (duration > 0) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        _position.value = clamped
        controller.seekTo(clamped)
    }

    fun seekBy(deltaMs: Long) {
        val current = _position.value
        seekTo(current + deltaMs)
    }

    fun skipToNext() {
        val controller = mediaController ?: return
        val crossfadeSec = _playbackState.value.crossfadeSeconds

        if (crossfadeSec > 0 && controller.isPlaying) {
            fadeJob?.cancel()
            fadeJob = coroutineScope.launch(Dispatchers.Main) {
                val steps = 8
                val halfDurationMs = (crossfadeSec * 250L).coerceIn(200L, 1500L)
                val stepDelay = halfDurationMs / steps
                for (i in (steps - 1) downTo 0) {
                    delay(stepDelay)
                    applyTransportFade(i / steps.toFloat())
                }
                executeSkipNext()
                for (i in 1..steps) {
                    delay(stepDelay)
                    applyTransportFade(i / steps.toFloat())
                }
                applyTransportFade(1.0f)
            }
        } else {
            executeSkipNext()
        }
    }

    private fun executeSkipNext() {
        val controller = mediaController ?: return
        val queue = currentPlaylistSongs
        val nextIndex = if (controller.nextMediaItemIndex != androidx.media3.common.C.INDEX_UNSET) {
            controller.nextMediaItemIndex
        } else if (controller.mediaItemCount > 0) {
            0
        } else -1

        if (nextIndex in queue.indices) {
            val nextSong = queue[nextIndex]
            _playbackState.update {
                it.copy(
                    currentSong = nextSong,
                    isPlaying = controller.playWhenReady,
                    durationMs = nextSong.durationMs
                )
            }
        }

        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (controller.mediaItemCount > 0) {
            controller.seekToDefaultPosition(0)
        }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        persistence.saveCrossfadeSeconds(seconds)
        _playbackState.update { it.copy(crossfadeSeconds = seconds) }
    }

    fun setResumeOnHeadsetConnect(enabled: Boolean) {
        persistence.saveResumeOnHeadsetConnect(enabled)
        _playbackState.update { it.copy(isResumeOnHeadsetConnect = enabled) }
    }

    fun clearQueue() {
        queueLoadingJob?.cancel()
        val controller = mediaController ?: return
        currentPlaylistSongs = emptyList()
        persistence.clearQueue()
        controller.clearMediaItems()
        _playbackState.update {
            it.copy(
                queue = emptyList(),
                currentSong = null,
                isPlaying = false,
                durationMs = 0L
            )
        }
    }

    fun skipToPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3000L) {
            controller.seekTo(0L)
            _position.value = 0L
        } else {
            val queue = currentPlaylistSongs
            val prevIndex = if (controller.previousMediaItemIndex != androidx.media3.common.C.INDEX_UNSET) {
                controller.previousMediaItemIndex
            } else 0

            if (prevIndex in queue.indices) {
                val prevSong = queue[prevIndex]
                _playbackState.update {
                    it.copy(
                        currentSong = prevSong,
                        isPlaying = controller.playWhenReady,
                        durationMs = prevSong.durationMs
                    )
                }
            }

            if (controller.hasPreviousMediaItem()) {
                controller.seekToPreviousMediaItem()
            } else {
                controller.seekTo(0L)
                _position.value = 0L
            }
        }
    }

    fun toggleRepeatMode() {
        val controller = mediaController ?: return
        val nextMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        controller.repeatMode = nextMode
        _playbackState.update { it.copy(repeatMode = nextMode) }
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        val targetShuffle = !controller.shuffleModeEnabled
        controller.shuffleModeEnabled = targetShuffle
        _playbackState.update { it.copy(isShuffleEnabled = targetShuffle) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val controller = mediaController ?: return
        controller.setPlaybackSpeed(speed)
        _playbackState.update { it.copy(playbackSpeed = speed) }
    }

    /** Sleep timer and micro fades only. Gain belongs to the DSP, not to the player. */
    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        if (gainCoordinator != null) {
            gainCoordinator.setSleepTimerFactor(clamped)
        } else {
            mediaController?.volume = clamped
        }
    }

    fun setSkipSilence(enabled: Boolean) {
        persistence.saveSkipSilence(enabled)
        _playbackState.update { it.copy(isSkipSilenceEnabled = enabled) }
        val bundle = android.os.Bundle().apply {
            putBoolean(PlaybackService.EXTRA_SKIP_SILENCE, enabled)
        }
        mediaController?.sendCustomCommand(
            androidx.media3.session.SessionCommand(PlaybackService.COMMAND_SET_SKIP_SILENCE, android.os.Bundle.EMPTY),
            bundle
        )
    }

    fun setHiResFloatEnabled(enabled: Boolean) {
        persistence.saveHiResFloatOutput(enabled)
        _playbackState.update { it.copy(isHiResFloatEnabled = enabled) }
        mediaController?.sendCustomCommand(
            androidx.media3.session.SessionCommand(PlaybackService.COMMAND_REBUILD_PLAYER, android.os.Bundle.EMPTY),
            android.os.Bundle.EMPTY
        )
    }

    fun playNext(song: Song) {
        val controller = mediaController ?: return
        val currentIndex = controller.currentMediaItemIndex
        val targetIndex = (currentIndex + 1).coerceAtMost(currentPlaylistSongs.size)

        val updated = currentPlaylistSongs.toMutableList()
        updated.add(targetIndex, song)
        currentPlaylistSongs = updated

        controller.addMediaItem(targetIndex, song.toMediaItem())
        _playbackState.update { it.copy(queue = updated) }
        persistQueue()
    }

    fun addToQueue(song: Song) {
        val controller = mediaController ?: return
        val updated = currentPlaylistSongs.toMutableList()
        updated.add(song)
        currentPlaylistSongs = updated

        controller.addMediaItem(song.toMediaItem())
        _playbackState.update { it.copy(queue = updated) }
        persistQueue()
    }

    fun addAllToQueue(songs: List<Song>) {
        val controller = mediaController ?: return
        if (songs.isEmpty()) return
        val updated = currentPlaylistSongs.toMutableList()
        updated.addAll(songs)
        currentPlaylistSongs = updated

        if (songs.size <= IPC_BATCH_SIZE) {
            controller.addMediaItems(songs.map { it.toMediaItem() })
        } else {
            coroutineScope.launch(Dispatchers.Main) {
                songs.chunked(IPC_BATCH_SIZE).forEach { chunk ->
                    if (currentPlaylistSongs !== updated) return@launch
                    controller.addMediaItems(chunk.map { it.toMediaItem() })
                }
            }
        }
        _playbackState.update { it.copy(queue = updated) }
        persistQueue()
    }

    fun playNextBatch(songs: List<Song>) {
        val controller = mediaController ?: return
        if (songs.isEmpty()) return
        val currentIndex = controller.currentMediaItemIndex
        val targetIndex = if (currentIndex >= 0 && currentIndex < currentPlaylistSongs.size) currentIndex + 1 else 0
        val updated = currentPlaylistSongs.toMutableList()
        updated.addAll(targetIndex, songs)
        currentPlaylistSongs = updated

        if (songs.size <= IPC_BATCH_SIZE) {
            controller.addMediaItems(targetIndex, songs.map { it.toMediaItem() })
        } else {
            coroutineScope.launch(Dispatchers.Main) {
                var insertPos = targetIndex
                songs.chunked(IPC_BATCH_SIZE).forEach { chunk ->
                    if (currentPlaylistSongs !== updated) return@launch
                    controller.addMediaItems(insertPos, chunk.map { it.toMediaItem() })
                    insertPos += chunk.size
                }
            }
        }
        _playbackState.update { it.copy(queue = updated) }
        persistQueue()
    }

    fun removeQueueItem(index: Int) {
        val controller = mediaController ?: return
        if (index !in currentPlaylistSongs.indices) return

        val updated = currentPlaylistSongs.toMutableList()
        updated.removeAt(index)
        currentPlaylistSongs = updated

        controller.removeMediaItem(index)
        _playbackState.update { it.copy(queue = updated) }
        persistQueue()
    }

    fun removeSongsFromQueue(songIds: Set<Long>) {
        if (songIds.isEmpty()) return
        val controller = mediaController ?: return
        val indicesToRemove = currentPlaylistSongs.indices.filter { currentPlaylistSongs[it].id in songIds }
        if (indicesToRemove.isEmpty()) return

        val updated = currentPlaylistSongs.toMutableList()
        for (idx in indicesToRemove.asReversed()) {
            updated.removeAt(idx)
            if (idx < controller.mediaItemCount) {
                controller.removeMediaItem(idx)
            }
        }
        currentPlaylistSongs = updated

        val currentMediaId = controller.currentMediaItem?.mediaId
        val nextCurrent = resolveCurrentSong(currentMediaId)
        _playbackState.update {
            it.copy(
                queue = updated,
                currentSong = nextCurrent,
                isPlaying = if (updated.isEmpty()) false else it.isPlaying,
                durationMs = nextCurrent?.durationMs ?: 0L
            )
        }
        persistQueue()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val controller = mediaController ?: return
        if (fromIndex !in currentPlaylistSongs.indices || toIndex !in currentPlaylistSongs.indices) return

        val updated = currentPlaylistSongs.toMutableList()
        val item = updated.removeAt(fromIndex)
        updated.add(toIndex, item)
        currentPlaylistSongs = updated

        controller.moveMediaItem(fromIndex, toIndex)
        _playbackState.update { it.copy(queue = updated) }
        persistQueue()
    }

    fun playQueueIndex(index: Int) {
        val controller = mediaController ?: return
        if (index in currentPlaylistSongs.indices) {
            controller.seekToDefaultPosition(index)
            controller.play()
        }
    }

    private companion object {
        const val IPC_BATCH_SIZE = 60
    }

    fun release() {
        queueLoadingJob?.cancel()
        queueLoadingJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        stopProgressTracker()
        controllerFuture?.let {
            MediaController.releaseFuture(it)
        }
        mediaController = null
    }

    private inner class PlayerListener : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncState()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) onTrackEnded?.invoke()
            val newSong = resolveCurrentSong(mediaItem?.mediaId)
            if (newSong != null) {
                _playbackState.update {
                    it.copy(
                        currentSong = newSong,
                        durationMs = newSong.durationMs
                    )
                }
            }
            syncState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncState()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _playbackState.update { it.copy(repeatMode = repeatMode) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _playbackState.update { it.copy(isShuffleEnabled = shuffleModeEnabled) }
        }

        override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
            _playbackState.update { it.copy(playbackSpeed = playbackParameters.speed) }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            val controller = mediaController ?: return
            _position.value = controller.currentPosition.coerceAtLeast(0L)
            syncState()
        }
    }
}
