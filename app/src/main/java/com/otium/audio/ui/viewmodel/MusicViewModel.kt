package com.otium.audio.ui.viewmodel

import android.content.IntentSender
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.otium.audio.BuildConfig
import com.otium.audio.data.local.entity.PlaylistEntity
import com.otium.audio.data.model.AudioAlbum
import com.otium.audio.data.model.AudioArtist
import com.otium.audio.data.model.AudioFolder
import com.otium.audio.data.model.Song
import com.otium.audio.data.model.SortOrder
import com.otium.audio.data.repository.AudioRepository
import com.otium.audio.data.repository.TagUpdateResult
import com.otium.audio.data.update.UpdateChecker
import com.otium.audio.playback.EqualizerController
import com.otium.audio.playback.MusicController
import com.otium.audio.playback.SleepTimerController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PendingTagWriteRequest(
    val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val intentSender: IntentSender
)

@OptIn(FlowPreview::class)
class MusicViewModel(
    private val repository: AudioRepository,
    private val musicController: MusicController,
    private val equalizerController: EqualizerController,
    private val sleepTimerController: SleepTimerController,
    private val initialHasPermission: Boolean = false,
    private val savedStateHandle: SavedStateHandle? = null
) : ViewModel() {

    private val initialTab = savedStateHandle?.get<String>("selected_tab")
        ?.let { runCatching { LibraryTab.valueOf(it) }.getOrNull() }
        ?: LibraryTab.TRACKS

    private val initialSortOrder = savedStateHandle?.get<String>("sort_order")
        ?.let { runCatching { SortOrder.valueOf(it) }.getOrNull() }
        ?: repository.getSortOrder()

    private val _uiState = MutableStateFlow(
        MusicUiState(
            selectedTab = initialTab,
            sortOrder = initialSortOrder,
            minDurationSeconds = repository.getMinDurationSeconds(),
            blacklistedFolders = repository.getBlacklistedFolders(),
            isLoudnessNormalizationEnabled = equalizerController.state.value.isLoudnessNormalizationEnabled,
            isDarkMode = repository.isDarkMode(),
            hasStoragePermission = initialHasPermission
        )
    )
    val uiState: StateFlow<MusicUiState> = _uiState.asStateFlow()

    /** Ticks four times a second while playing; collected only by the progress widgets. */
    val position: StateFlow<Long> = musicController.position

    private val _waveformPeaks = MutableStateFlow<FloatArray?>(null)
    val waveformPeaks: StateFlow<FloatArray?> = _waveformPeaks.asStateFlow()

    private val _pendingTagWrite = MutableStateFlow<PendingTagWriteRequest?>(null)
    val pendingTagWrite: StateFlow<PendingTagWriteRequest?> = _pendingTagWrite.asStateFlow()

    val currentSong: StateFlow<Song?> = musicController.playbackState
        .map { it.currentSong }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val isPlaying: StateFlow<Boolean> = musicController.playbackState
        .map { it.isPlaying }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val isScanning: StateFlow<Boolean> = repository.isScanningFlow()
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val searchQuery = MutableStateFlow("")

    private var libraryLoaded = false
    private var lastRecordedSongId: Long? = null
    private var lastWaveformSongId: Long? = null
    private var waveformJob: Job? = null
    private var sessionRestored = false
    private var playlistSongsJob: Job? = null

    init {
        if (initialHasPermission) {
            libraryLoaded = true
            loadLibrary()
        }
        restoreSession()
        observePlaybackState()
        observeEqualizer()
        observeSleepTimer()
        observeSearch()
        observeScanningState()
        checkForUpdates()
    }

    // --- Library -----------------------------------------------------------

    fun onPermissionGranted() {
        _uiState.update { it.copy(hasStoragePermission = true) }
        if (libraryLoaded) return
        libraryLoaded = true
        repository.refresh()
        loadLibrary()
    }

    private fun loadLibrary() {
        viewModelScope.launch(Dispatchers.Default) {
            runCatching {
                var lastSongsRef: List<Song>? = null
                var cachedArtists: List<AudioArtist> = emptyList()
                var cachedAlbums: List<AudioAlbum> = emptyList()

                combine(
                    repository.getAllSongsFlow(),
                    repository.getFavoritesFlow(),
                    repository.getFoldersFlow(),
                    repository.getPlaylistsFlow()
                ) { songs, favorites, folders, playlists ->
                    Library(songs, favorites, folders, playlists)
                }
                    .combine(repository.getRecentlyPlayedFlow()) { lib, played ->
                        lib.copy(recentlyPlayed = played)
                    }
                    .combine(repository.getMostPlayedFlow(MOST_PLAYED_LIMIT)) { lib, top ->
                        lib.copy(mostPlayed = top)
                    }
                    .combine(repository.getRecentlyAddedFlow()) { lib, added ->
                        lib.copy(recentlyAdded = added)
                    }
                    .combine(repository.getWeeklyRotationFlow()) { lib, weekly ->
                        lib.copy(weeklyRotation = weekly)
                    }
                    .combine(repository.getForgottenGemsFlow()) { lib, gems ->
                        lib.copy(forgottenGems = gems)
                    }
                    .conflate()
                    .collect { lib ->
                        if (lib.songs !== lastSongsRef) {
                            lastSongsRef = lib.songs
                            cachedArtists = AudioArtist.extractArtistsFromSongs(lib.songs)
                            cachedAlbums = AudioAlbum.extractAlbumsFromSongs(lib.songs)
                        }
                        _uiState.update {
                            it.copy(
                                songs = lib.songs,
                                artists = cachedArtists,
                                albums = cachedAlbums,
                                favorites = lib.favorites,
                                folders = lib.folders,
                                playlists = lib.playlists,
                                history = lib.recentlyPlayed,
                                mostPlayed = lib.mostPlayed,
                                recentlyAdded = lib.recentlyAdded,
                                weeklyRotation = lib.weeklyRotation,
                                forgottenGems = lib.forgottenGems
                            )
                        }
                    }
            }.onFailure { e ->
                android.util.Log.e("MusicViewModel", "Error collecting library flows", e)
            }
        }
    }

    private fun restoreSession() {
        if (!musicController.hasSavedSession()) return
        viewModelScope.launch {
            runCatching {
                combine(
                    repository.getAllSongsFlow(),
                    musicController.playbackState.map { it.isConnected }.distinctUntilChanged()
                ) { songs, connected -> songs to connected }
                    .collect { (songs, connected) ->
                        if (sessionRestored || !connected || songs.isEmpty()) return@collect
                        sessionRestored = musicController.restoreQueue(songs)
                    }
            }.onFailure { e ->
                android.util.Log.e("MusicViewModel", "Error restoring session", e)
            }
        }
    }

    private fun observePlaybackState() {
        viewModelScope.launch {
            runCatching {
                musicController.playbackState.collectLatest { playback ->
                    _uiState.update { it.copy(playbackState = playback) }

                    val song = playback.currentSong ?: return@collectLatest
                    equalizerController.setTrackReplayGainDb(song.replayGainDb)

                    if (song.id != lastWaveformSongId) {
                        lastWaveformSongId = song.id
                        _waveformPeaks.value = null
                        waveformJob?.cancel()
                        waveformJob = viewModelScope.launch(Dispatchers.IO) {
                            _waveformPeaks.value = repository.getWaveformPeaks(song)
                        }
                    }

                    if (song.id != lastRecordedSongId) {
                        lastRecordedSongId = song.id
                        runCatching { repository.recordHistory(song.id) }
                    }
                }
            }.onFailure { e ->
                android.util.Log.e("MusicViewModel", "Error observing playback state", e)
            }
        }
    }

    private fun observeEqualizer() {
        viewModelScope.launch {
            equalizerController.state.collectLatest { state ->
                _uiState.update {
                    it.copy(
                        equalizerState = state,
                        isLoudnessNormalizationEnabled = state.isLoudnessNormalizationEnabled
                    )
                }
            }
        }
    }

    private fun observeSleepTimer() {
        viewModelScope.launch {
            sleepTimerController.state.collectLatest { state ->
                _uiState.update { it.copy(sleepTimerState = state) }
            }
        }
    }

    private fun observeSearch() {
        viewModelScope.launch {
            searchQuery
                .debounce(SEARCH_DEBOUNCE_MS)
                .distinctUntilChanged()
                .collectLatest { query ->
                    if (query.isBlank()) {
                        _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
                    } else {
                        _uiState.update { it.copy(isSearching = true) }
                        repository.searchSongs(query).collectLatest { results ->
                            _uiState.update { it.copy(searchResults = results) }
                        }
                    }
                }
        }
    }

    private fun observeScanningState() {
        viewModelScope.launch {
            repository.isScanningFlow().collectLatest { scanning ->
                _uiState.update { it.copy(isScanning = scanning) }
            }
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            delay(UPDATE_CHECK_DELAY_MS)
            UpdateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)?.let { update ->
                _uiState.update { it.copy(availableUpdate = update) }
            }
        }
    }

    fun dismissUpdate() = _uiState.update { it.copy(availableUpdate = null) }

    // --- Navigation --------------------------------------------------------

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchQuery.value = query
    }

    fun setSortOrder(order: SortOrder) {
        savedStateHandle?.set("sort_order", order.name)
        repository.setSortOrder(order)
        _uiState.update { it.copy(sortOrder = order) }
    }

    fun selectTab(tab: LibraryTab) {
        savedStateHandle?.set("selected_tab", tab.name)
        _uiState.update {
            it.copy(
                selectedTab = tab,
                selectedPlaylist = null,
                selectedFolder = null,
                selectedArtist = null,
                selectedAlbum = null
            )
        }
        playlistSongsJob?.cancel()
    }

    fun selectArtist(artist: AudioArtist) = _uiState.update { it.copy(selectedArtist = artist) }
    fun clearSelectedArtist() = _uiState.update { it.copy(selectedArtist = null) }

    fun selectAlbum(album: AudioAlbum) = _uiState.update { it.copy(selectedAlbum = album) }
    fun clearSelectedAlbum() = _uiState.update { it.copy(selectedAlbum = null) }

    fun selectFolder(folder: AudioFolder) = _uiState.update { it.copy(selectedFolder = folder) }
    fun clearSelectedFolder() = _uiState.update { it.copy(selectedFolder = null) }

    fun selectPlaylist(playlist: PlaylistEntity) {
        _uiState.update { it.copy(selectedPlaylist = playlist) }
        playlistSongsJob?.cancel()
        playlistSongsJob = viewModelScope.launch {
            repository.getSongsForPlaylistFlow(playlist.playlistId).collect { songs ->
                _uiState.update { it.copy(selectedPlaylistSongs = songs) }
            }
        }
    }

    fun clearSelectedPlaylist() {
        playlistSongsJob?.cancel()
        playlistSongsJob = null
        _uiState.update { it.copy(selectedPlaylist = null, selectedPlaylistSongs = emptyList()) }
    }

    fun setNowPlayingExpanded(expanded: Boolean) =
        _uiState.update { it.copy(isNowPlayingExpanded = expanded) }

    fun openTagEditor(song: Song?) = _uiState.update { it.copy(songToEdit = song) }

    // --- Playback ----------------------------------------------------------

    fun playSong(song: Song, playlist: List<Song>, forceRestart: Boolean = false) {
        sessionRestored = true
        musicController.playSong(song, playlist, forceRestart)
    }
    fun togglePlayPause() = musicController.togglePlayPause()
    fun seekTo(positionMs: Long) = musicController.seekTo(positionMs)
    fun seekBy(deltaMs: Long) = musicController.seekBy(deltaMs)
    fun skipToNext() = musicController.skipToNext()
    fun skipToPrevious() = musicController.skipToPrevious()
    fun toggleRepeatMode() = musicController.toggleRepeatMode()
    fun toggleShuffle() = musicController.toggleShuffle()
    fun setPlaybackSpeed(speed: Float) = musicController.setPlaybackSpeed(speed)
    fun setSkipSilence(enabled: Boolean) = musicController.setSkipSilence(enabled)
    fun toggleHiResFloat(enabled: Boolean) = musicController.setHiResFloatEnabled(enabled)

    fun playNext(song: Song) = musicController.playNext(song)
    fun addToQueue(song: Song) = musicController.addToQueue(song)
    fun addSelectedToQueue(songs: List<Song>) {
        musicController.addAllToQueue(songs)
        clearSongSelection()
    }
    fun playSelectedNext(songs: List<Song>) {
        musicController.playNextBatch(songs)
        clearSongSelection()
    }
    fun removeQueueItem(index: Int) = musicController.removeQueueItem(index)
    fun moveQueueItem(fromIndex: Int, toIndex: Int) =
        musicController.moveQueueItem(fromIndex, toIndex)
    fun playQueueIndex(index: Int) = musicController.playQueueIndex(index)

    // --- Library mutation --------------------------------------------------

    fun toggleFavorite(song: Song) {
        viewModelScope.launch { repository.toggleFavorite(song.id) }
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch { repository.createPlaylist(trimmed) }
    }

    fun createPlaylistAndAddSongs(name: String, songIds: Collection<Long>) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val playlistId = repository.createPlaylist(trimmed)
            songIds.forEach { songId ->
                repository.addSongToPlaylist(playlistId, songId)
            }
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            if (_uiState.value.selectedPlaylist?.playlistId == playlistId) clearSelectedPlaylist()
        }
    }

    fun addSongToPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch { repository.addSongToPlaylist(playlistId, songId) }
    }

    fun addSongsToPlaylist(playlistId: Long, songIds: Collection<Long>) {
        viewModelScope.launch {
            songIds.forEach { songId ->
                repository.addSongToPlaylist(playlistId, songId)
            }
            clearSongSelection()
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch { repository.removeSongFromPlaylist(playlistId, songId) }
    }

    fun saveSongMetadata(songId: Long, title: String, artist: String, album: String) {
        viewModelScope.launch {
            when (val res = repository.updateSongMetadata(songId, title, artist, album)) {
                is TagUpdateResult.NeedsPermission -> {
                    _pendingTagWrite.value = PendingTagWriteRequest(
                        songId = songId,
                        title = title,
                        artist = artist,
                        album = album,
                        intentSender = res.intentSender
                    )
                }
                TagUpdateResult.Success, TagUpdateResult.Failed -> {
                    _uiState.update { it.copy(songToEdit = null) }
                }
            }
        }
    }

    fun onTagWritePermissionResult(granted: Boolean) {
        val pending = _pendingTagWrite.value
        _pendingTagWrite.value = null
        if (granted && pending != null) {
            saveSongMetadata(pending.songId, pending.title, pending.artist, pending.album)
        } else {
            _uiState.update { it.copy(songToEdit = null) }
        }
    }

    fun rescanLibrary() = repository.refresh()

    // --- Multi-Select & Batch Actions --------------------------------------

    fun startSelectionMode(initialSongId: Long? = null) {
        _uiState.update {
            it.copy(
                isSelectionMode = true,
                selectedSongIds = if (initialSongId != null) setOf(initialSongId) else emptySet()
            )
        }
    }

    fun toggleSongSelection(songId: Long) {
        _uiState.update { state ->
            val newSelected = state.selectedSongIds.toMutableSet()
            if (newSelected.contains(songId)) {
                newSelected.remove(songId)
            } else {
                newSelected.add(songId)
            }
            state.copy(
                isSelectionMode = newSelected.isNotEmpty(),
                selectedSongIds = newSelected
            )
        }
    }

    fun selectAllSongs(songs: List<Song>) {
        _uiState.update { state ->
            val allIds = songs.map { it.id }.toSet()
            if (state.selectedSongIds.size == allIds.size && state.selectedSongIds.containsAll(allIds)) {
                state.copy(isSelectionMode = false, selectedSongIds = emptySet())
            } else {
                state.copy(isSelectionMode = true, selectedSongIds = allIds)
            }
        }
    }

    fun clearSongSelection() {
        _uiState.update { it.copy(isSelectionMode = false, selectedSongIds = emptySet()) }
    }

    // --- Equalizer ---------------------------------------------------------

    fun toggleEqualizer(enabled: Boolean) = equalizerController.setEnabled(enabled)
    fun setAutoPreAmp(enabled: Boolean) = equalizerController.setAutoPreAmp(enabled)
    fun setPreAmpGain(gainDb: Float) = equalizerController.setPreAmpGain(gainDb)
    fun setEqualizerBandLevel(bandIndex: Short, levelDb: Float) =
        equalizerController.setBandLevel(bandIndex, levelDb)
    fun setBassBoost(strength: Int) = equalizerController.setBassBoost(strength)
    fun setVirtualizer(strength: Int) = equalizerController.setVirtualizer(strength)
    fun applyEqualizerPreset(preset: String) = equalizerController.applyPreset(preset)
    fun setReverb(strength: Int, preset: String? = null) = equalizerController.setReverb(strength, preset)
    fun setReverbPreset(preset: String) = equalizerController.setReverbPreset(preset)
    fun setChorus(strength: Int) = equalizerController.setChorus(strength)
    fun setClarity(strength: Int) = equalizerController.setClarity(strength)
    fun toggleCrossfeed(enabled: Boolean) = equalizerController.setCrossfeed(enabled)

    // --- Sleep timer -------------------------------------------------------

    fun startSleepTimer(minutes: Int) = sleepTimerController.startTimer(minutes)
    fun startSleepEndOfTrack() = sleepTimerController.startEndOfTrackTimer()
    fun cancelSleepTimer() = sleepTimerController.cancelTimer()
    fun addSleepTimerMinutes(minutes: Int) = sleepTimerController.addMinutes(minutes)

    // --- Queue & Playback Actions ---

    fun clearQueue() = musicController.clearQueue()

    fun saveQueueAsPlaylist(name: String) {
        viewModelScope.launch {
            val queue = _uiState.value.playbackState.queue
            if (queue.isEmpty()) return@launch
            val playlistId = repository.createPlaylist(name)
            if (playlistId > 0) {
                queue.forEach { song ->
                    repository.addSongToPlaylist(playlistId, song.id)
                }
            }
        }
    }

    fun setCrossfadeSeconds(seconds: Int) = musicController.setCrossfadeSeconds(seconds)
    fun setResumeOnHeadsetConnect(enabled: Boolean) = musicController.setResumeOnHeadsetConnect(enabled)

    // --- Library & Audiophile Settings ---

    fun setMinDurationSeconds(seconds: Int) {
        repository.setMinDurationSeconds(seconds)
        _uiState.update { it.copy(minDurationSeconds = seconds) }
    }

    fun toggleFolderBlacklist(folderPath: String) {
        val current = repository.getBlacklistedFolders().toMutableSet()
        if (!current.add(folderPath)) {
            current.remove(folderPath)
        }
        repository.setBlacklistedFolders(current)
        _uiState.update { it.copy(blacklistedFolders = current) }
    }

    fun toggleLoudnessNormalization(enabled: Boolean) {
        equalizerController.setLoudnessNormalization(enabled)
        _uiState.update { it.copy(isLoudnessNormalizationEnabled = enabled) }
    }

    fun toggleDarkMode() {
        val newMode = !_uiState.value.isDarkMode
        _uiState.update { it.copy(isDarkMode = newMode) }
        repository.setDarkMode(newMode)
    }

    fun setDarkMode(enabled: Boolean) {
        _uiState.update { it.copy(isDarkMode = enabled) }
        repository.setDarkMode(enabled)
    }

    fun exportBackup(onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val json = runCatching { repository.exportBackupJson() }.getOrNull()
            onResult(json)
        }
    }

    fun importBackup(jsonString: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = runCatching { repository.importBackupJson(jsonString) }.getOrDefault(false)
            if (ok) {
                val restoredOrder = repository.getSortOrder()
                val restoredDark = repository.isDarkMode()
                val restoredMinDur = repository.getMinDurationSeconds()
                _uiState.update {
                    it.copy(
                        sortOrder = restoredOrder,
                        isDarkMode = restoredDark,
                        minDurationSeconds = restoredMinDur
                    )
                }
                repository.refresh()
            }
            onResult(ok)
        }
    }

    private data class Library(
        val songs: List<Song>,
        val favorites: List<Song>,
        val folders: List<AudioFolder>,
        val playlists: List<PlaylistEntity>,
        val recentlyPlayed: List<Song> = emptyList(),
        val mostPlayed: List<Song> = emptyList(),
        val recentlyAdded: List<Song> = emptyList(),
        val weeklyRotation: List<Song> = emptyList(),
        val forgottenGems: List<Song> = emptyList()
    )

    class Factory(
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
            MusicViewModel(repository, musicController, equalizerController, sleepTimerController, initialHasPermission) as T
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 60L
        const val MOST_PLAYED_LIMIT = 50
        const val UPDATE_CHECK_DELAY_MS = 3_000L
    }
}
