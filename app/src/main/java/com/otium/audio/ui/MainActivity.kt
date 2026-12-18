package com.otium.audio.ui

import android.content.Context
import android.content.pm.PackageManager
import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.otium.audio.OtiumApplication
import com.otium.audio.audio.dsp.VisualizerBridge
import com.otium.audio.data.model.Song
import com.otium.audio.ui.components.DeleteSongDialog
import com.otium.audio.ui.components.DeleteSongsDialog
import com.otium.audio.ui.components.EqualizerSheet
import com.otium.audio.ui.components.PlaylistPickerBottomSheet
import com.otium.audio.ui.components.SongOptionsBottomSheet
import com.otium.audio.ui.components.TrackDetailsBottomSheet
import com.otium.audio.ui.screens.CreatePlaylistDialog
import com.otium.audio.ui.screens.HomeScreen
import com.otium.audio.ui.screens.NowPlayingScreen
import com.otium.audio.ui.screens.PermissionScreen
import com.otium.audio.ui.theme.DarkSurface
import com.otium.audio.ui.theme.LocalAnimatedVisibilityScope
import com.otium.audio.ui.theme.LocalSharedTransitionScope
import com.otium.audio.ui.theme.OtiumAudioTheme
import com.otium.audio.ui.viewmodel.MusicViewModel
import com.otium.audio.ui.actions.PlaybackActions
import com.otium.audio.ui.actions.EqualizerActions
import com.otium.audio.ui.actions.QueueActions
import com.otium.audio.ui.actions.SleepTimerActions
import com.otium.audio.ui.actions.LibraryActions

class MainActivity : ComponentActivity() {

    private val viewModel: MusicViewModel by viewModels {
        val app = application as OtiumApplication
        MusicViewModel.Factory(
            repository = app.repository,
            musicController = app.musicController,
            equalizerController = app.equalizerController,
            sleepTimerController = app.sleepTimerController,
            initialHasPermission = hasRequiredAudioPermission(this)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            val pendingTagWrite by viewModel.pendingTagWrite.collectAsState()

            val tagWriteConsentLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                viewModel.onTagWritePermissionResult(result.resultCode == RESULT_OK)
            }

            LaunchedEffect(pendingTagWrite) {
                pendingTagWrite?.let { req ->
                    runCatching {
                        tagWriteConsentLauncher.launch(
                            IntentSenderRequest.Builder(req.intentSender).build()
                        )
                    }.onFailure {
                        viewModel.onTagWritePermissionResult(false)
                    }
                }
            }

            val activeThemePreset by com.otium.audio.ui.theme.VisualStudiosPreferences
                .themePreset(this@MainActivity)
                .collectAsState()
            val isAdaptiveTheme by com.otium.audio.ui.theme.VisualStudiosPreferences
                .isAdaptiveTheme(this@MainActivity)
                .collectAsState()
            val activeArtUri = uiState.playbackState.currentSong?.albumArtUri ?: android.net.Uri.EMPTY
            val trackColors = com.otium.audio.ui.theme.rememberTrackColors(this@MainActivity, activeArtUri)
            val animatedAdaptiveAccent by animateColorAsState(
                targetValue = if (isAdaptiveTheme && activeArtUri != android.net.Uri.EMPTY) {
                    trackColors.vibrant
                } else {
                    activeThemePreset.previewAccent
                },
                animationSpec = tween(550),
                label = "global_adaptive_accent"
            )

            OtiumAudioTheme(
                darkTheme = uiState.isDarkMode,
                themePreset = activeThemePreset,
                adaptiveAccent = if (isAdaptiveTheme && activeArtUri != android.net.Uri.EMPTY) animatedAdaptiveAccent else null
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = androidx.compose.material3.MaterialTheme.colorScheme.background
                ) {
                    var showHomeEqualizer by rememberSaveable { mutableStateOf(false) }
                    var songToDelete by remember { mutableStateOf<Song?>(null) }
                    var songsToDelete by remember { mutableStateOf<List<Song>?>(null) }
                    var songForOptions by remember { mutableStateOf<Song?>(null) }
                    var songForDetails by remember { mutableStateOf<Song?>(null) }
                    var songForPlaylistPicker by remember { mutableStateOf<Song?>(null) }
                    var pendingSongIdForNewPlaylist by rememberSaveable { mutableStateOf<Long?>(null) }
                    var showCreatePlaylistFromPicker by rememberSaveable { mutableStateOf(false) }

                    LaunchedEffect(Unit) {
                        if (hasRequiredAudioPermission(this@MainActivity)) {
                            viewModel.onPermissionGranted()
                        }
                        if (intent?.getBooleanExtra(com.otium.audio.ui.widget.OtiumAppWidgetProvider.EXTRA_OPEN_NOW_PLAYING, false) == true) {
                            viewModel.setNowPlayingExpanded(true)
                        }
                        kotlinx.coroutines.delay(2500L)
                        com.otium.audio.data.update.UpdateManager.checkForUpdates(this@MainActivity, force = false)
                    }

                    val managedBannerUpdate by com.otium.audio.data.update.UpdateManager.bannerUpdate.collectAsState()
                    val effectiveUiState = if (managedBannerUpdate != null && uiState.availableUpdate == null) {
                        uiState.copy(availableUpdate = managedBannerUpdate)
                    } else {
                        uiState
                    }

                    val playbackActions = remember(viewModel) {
                        PlaybackActions(
                            onPlayPause = viewModel::togglePlayPause,
                            onSeekTo = viewModel::seekTo,
                            onSeekBy = viewModel::seekBy,
                            onSkipNext = viewModel::skipToNext,
                            onSkipPrevious = viewModel::skipToPrevious,
                            onToggleRepeat = viewModel::toggleRepeatMode,
                            onToggleShuffle = viewModel::toggleShuffle,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onSetPlaybackSpeed = viewModel::setPlaybackSpeed,
                            onToggleSkipSilence = viewModel::setSkipSilence,
                            onToggleHiResFloat = viewModel::toggleHiResFloat,
                            onToggleLoudnessNormalization = viewModel::toggleLoudnessNormalization,
                            onSetCrossfadeSeconds = viewModel::setCrossfadeSeconds,
                            onToggleResumeOnHeadsetConnect = viewModel::setResumeOnHeadsetConnect
                        )
                    }

                    val equalizerActions = remember(viewModel) {
                        EqualizerActions(
                            onToggle = viewModel::toggleEqualizer,
                            onToggleAutoPreAmp = viewModel::setAutoPreAmp,
                            onBandLevelChange = viewModel::setEqualizerBandLevel,
                            onBassBoostChange = viewModel::setBassBoost,
                            onVirtualizerChange = viewModel::setVirtualizer,
                            onPresetSelected = viewModel::applyEqualizerPreset,
                            onPreAmpChange = viewModel::setPreAmpGain,
                            onReverbChange = viewModel::setReverb,
                            onReverbPresetChange = viewModel::setReverbPreset,
                            onChorusChange = viewModel::setChorus,
                            onClarityChange = viewModel::setClarity,
                            onToggleCrossfeed = viewModel::toggleCrossfeed
                        )
                    }

                    val queueActions = remember(viewModel) {
                        QueueActions(
                            onPlayQueueIndex = viewModel::playQueueIndex,
                            onRemoveQueueItem = viewModel::removeQueueItem,
                            onMoveQueueItem = viewModel::moveQueueItem,
                            onClearQueue = viewModel::clearQueue,
                            onSaveQueueAsPlaylist = viewModel::saveQueueAsPlaylist
                        )
                    }

                    val sleepTimerActions = remember(viewModel) {
                        SleepTimerActions(
                            onStartTimer = viewModel::startSleepTimer,
                            onStartEndOfTrack = viewModel::startSleepEndOfTrack,
                            onCancelTimer = viewModel::cancelSleepTimer,
                            onAddMinutes = viewModel::addSleepTimerMinutes
                        )
                    }

                    val libraryActions = remember(viewModel) {
                        LibraryActions(
                            onTabSelected = viewModel::selectTab,
                            onSearchQueryChanged = viewModel::onSearchQueryChanged,
                            onSongSelected = viewModel::playSong,
                            onFavoriteToggle = viewModel::toggleFavorite,
                            onPlaylistSelected = viewModel::selectPlaylist,
                            onClearSelectedPlaylist = viewModel::clearSelectedPlaylist,
                            onFolderSelected = viewModel::selectFolder,
                            onClearSelectedFolder = viewModel::clearSelectedFolder,
                            onArtistSelected = viewModel::selectArtist,
                            onClearSelectedArtist = viewModel::clearSelectedArtist,
                            onAlbumSelected = viewModel::selectAlbum,
                            onClearSelectedAlbum = viewModel::clearSelectedAlbum,
                            onAddToPlaylist = viewModel::addSongToPlaylist,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onCreatePlaylist = viewModel::createPlaylist,
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onEditTagClick = viewModel::openTagEditor,
                            onSaveMetadata = viewModel::saveSongMetadata,
                            onSongLongPress = { songForOptions = it },
                            onDismissTagEditor = { viewModel.openTagEditor(null) },
                            onDismissUpdate = {
                                com.otium.audio.data.update.UpdateManager.dismissBanner()
                                viewModel.dismissUpdate()
                            },
                            onRescanLibrary = viewModel::rescanLibrary,
                            onSortOrderChanged = viewModel::setSortOrder,
                            onToggleDarkMode = viewModel::toggleDarkMode,
                            onStartSelection = { song -> viewModel.startSelectionMode(song?.id) },
                            onToggleSelection = viewModel::toggleSongSelection,
                            onSelectAll = viewModel::selectAllSongs,
                            onClearSelection = viewModel::clearSongSelection,
                            onAddBatchToPlaylist = viewModel::addSongsToPlaylist,
                            onAddBatchToQueue = viewModel::addSelectedToQueue,
                            onPlayBatchNext = viewModel::playSelectedNext,
                            onSetMinDurationSeconds = viewModel::setMinDurationSeconds,
                            onExportBackup = viewModel::exportBackup,
                            onImportBackup = viewModel::importBackup,
                            onRemoveSongFromPlaylist = viewModel::removeSongFromPlaylist
                        )
                    }

                    if (!uiState.hasStoragePermission) {
                        PermissionScreen(
                            onPermissionGranted = {
                                viewModel.onPermissionGranted()
                            }
                        )
                    } else {
                        @OptIn(ExperimentalSharedTransitionApi::class)
                        SharedTransitionLayout {
                            CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                                HomeScreen(
                                    uiState = effectiveUiState,
                                    positionFlow = viewModel.position,
                                    libraryActions = libraryActions,
                                    playbackActions = playbackActions,
                                    equalizerActions = equalizerActions,
                                    onOpenNowPlaying = { viewModel.setNowPlayingExpanded(true) },
                                    onOpenEqualizer = { showHomeEqualizer = true },
                                    onBatchDeleteClick = { songsToDelete = it }
                                )

                        if (songForOptions != null) {
                            SongOptionsBottomSheet(
                                song = songForOptions!!,
                                onPlayNext = {
                                    viewModel.playNext(songForOptions!!)
                                    songForOptions = null
                                },
                                onAddToQueue = {
                                    viewModel.addToQueue(songForOptions!!)
                                    songForOptions = null
                                },
                                onAddToPlaylistClick = {
                                    songForPlaylistPicker = songForOptions
                                    songForOptions = null
                                },
                                onEditTagClick = {
                                    viewModel.openTagEditor(songForOptions!!)
                                    songForOptions = null
                                },
                                onDeleteClick = {
                                    songToDelete = songForOptions
                                    songForOptions = null
                                },
                                onShowDetailsClick = {
                                    songForDetails = songForOptions
                                    songForOptions = null
                                },
                                playlistName = uiState.selectedPlaylist?.name,
                                onRemoveFromPlaylistClick = if (uiState.selectedPlaylist != null) {
                                    val plId = uiState.selectedPlaylist!!.playlistId
                                    val sId = songForOptions!!.id
                                    { viewModel.removeSongFromPlaylist(plId, sId) }
                                } else null,
                                onSelectMultipleClick = {
                                    val targetId = songForOptions?.id
                                    songForOptions = null
                                    viewModel.startSelectionMode(targetId)
                                },
                                onDismiss = { songForOptions = null }
                            )
                        }

                        if (songForDetails != null) {
                            TrackDetailsBottomSheet(
                                song = songForDetails!!,
                                onDismiss = { songForDetails = null }
                            )
                        }

                        if (songForPlaylistPicker != null) {
                            PlaylistPickerBottomSheet(
                                playlists = uiState.playlists,
                                songTitle = songForPlaylistPicker!!.displayTitle,
                                onSelectPlaylist = { playlist ->
                                    viewModel.addSongToPlaylist(playlist.playlistId, songForPlaylistPicker!!.id)
                                    songForPlaylistPicker = null
                                },
                                onCreateNewPlaylistClick = {
                                    pendingSongIdForNewPlaylist = songForPlaylistPicker?.id
                                    songForPlaylistPicker = null
                                    showCreatePlaylistFromPicker = true
                                },
                                onDismiss = { songForPlaylistPicker = null }
                            )
                        }

                        if (showCreatePlaylistFromPicker) {
                            CreatePlaylistDialog(
                                onDismiss = {
                                    pendingSongIdForNewPlaylist = null
                                    showCreatePlaylistFromPicker = false
                                },
                                onCreate = { name ->
                                    val targetId = pendingSongIdForNewPlaylist
                                    if (targetId != null) {
                                        viewModel.createPlaylistAndAddSongs(name, setOf(targetId))
                                    } else {
                                        viewModel.createPlaylist(name)
                                    }
                                    pendingSongIdForNewPlaylist = null
                                    showCreatePlaylistFromPicker = false
                                }
                            )
                        }

                        val activeDeleteList = songsToDelete ?: listOfNotNull(songToDelete)
                        if (activeDeleteList.isNotEmpty()) {
                            DeleteSongsDialog(
                                songs = activeDeleteList,
                                onDismiss = {
                                    songToDelete = null
                                    songsToDelete = null
                                },
                                onSongsDeleted = { deletedList ->
                                    val deletedIds = deletedList.map { it.id }.toSet()
                                    viewModel.removeSongsFromQueue(deletedIds)
                                    if (uiState.isSelectionMode) {
                                        viewModel.clearSongSelection()
                                    }
                                    songToDelete = null
                                    songsToDelete = null
                                }
                            )
                        }

                        if (showHomeEqualizer) {
                            EqualizerSheet(
                                state = uiState.equalizerState,
                                isPlaying = uiState.playbackState.isPlaying,
                                onToggleEnabled = equalizerActions.onToggle,
                                onBandLevelChange = equalizerActions.onBandLevelChange,
                                onBassBoostChange = equalizerActions.onBassBoostChange,
                                onVirtualizerChange = equalizerActions.onVirtualizerChange,
                                onPresetSelected = equalizerActions.onPresetSelected,
                                onPreAmpChange = equalizerActions.onPreAmpChange,
                                onAutoPreAmpToggle = equalizerActions.onToggleAutoPreAmp,
                                onReverbChange = equalizerActions.onReverbChange,
                                onReverbPresetChange = equalizerActions.onReverbPresetChange,
                                onChorusChange = equalizerActions.onChorusChange,
                                onClarityChange = equalizerActions.onClarityChange,
                                onToggleCrossfeed = equalizerActions.onToggleCrossfeed,
                                onDismiss = { showHomeEqualizer = false }
                            )
                        }

                        val hasActiveSubNavigation = !uiState.isNowPlayingExpanded && (
                            uiState.isSelectionMode ||
                                uiState.searchQuery.isNotBlank() ||
                                uiState.selectedPlaylist != null ||
                                uiState.selectedAlbum != null ||
                                uiState.selectedArtist != null ||
                                uiState.selectedFolder != null
                            )
                        BackHandler(enabled = hasActiveSubNavigation) {
                            when {
                                uiState.isSelectionMode -> viewModel.clearSongSelection()
                                uiState.searchQuery.isNotBlank() -> viewModel.onSearchQueryChanged("")
                                uiState.selectedPlaylist != null -> viewModel.clearSelectedPlaylist()
                                uiState.selectedAlbum != null -> viewModel.clearSelectedAlbum()
                                uiState.selectedArtist != null -> viewModel.clearSelectedArtist()
                                uiState.selectedFolder != null -> viewModel.clearSelectedFolder()
                            }
                        }

                        // Auto-collapse NowPlaying if queue is cleared
                        val currentSong = uiState.playbackState.currentSong
                        LaunchedEffect(currentSong, uiState.isNowPlayingExpanded) {
                            if (currentSong == null && uiState.isNowPlayingExpanded) {
                                viewModel.setNowPlayingExpanded(false)
                            }
                        }

                        // Smooth modal expansion for NowPlayingScreen (do NOT key on currentSong.id so open sheets survive track changes)
                        AnimatedVisibility(
                            visible = uiState.isNowPlayingExpanded && currentSong != null,
                            enter = slideInVertically(
                                initialOffsetY = { it },
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
                            ) + fadeIn(animationSpec = tween(durationMillis = 150)),
                            exit = slideOutVertically(
                                targetOffsetY = { it },
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
                            ) + fadeOut(animationSpec = tween(durationMillis = 150))
                        ) {
                            if (currentSong != null) {
                                BackHandler {
                                    viewModel.setNowPlayingExpanded(false)
                                }

                                CompositionLocalProvider(LocalAnimatedVisibilityScope provides this) {
                                    NowPlayingScreen(
                                        song = currentSong,
                                        isPlaying = uiState.playbackState.isPlaying,
                                        positionFlow = viewModel.position,
                                        waveformPeaksFlow = viewModel.waveformPeaks,
                                        durationMs = uiState.playbackState.durationMs,
                                        repeatMode = uiState.playbackState.repeatMode,
                                        isShuffleEnabled = uiState.playbackState.isShuffleEnabled,
                                        playbackSpeed = uiState.playbackState.playbackSpeed,
                                        equalizerState = uiState.equalizerState,
                                        queue = if (uiState.playbackState.queue.isNotEmpty()) uiState.playbackState.queue else uiState.songs,
                                        sleepTimerState = uiState.sleepTimerState,
                                        playbackActions = playbackActions,
                                        equalizerActions = equalizerActions,
                                        queueActions = queueActions,
                                        sleepTimerActions = sleepTimerActions,
                                        onCollapse = { viewModel.setNowPlayingExpanded(false) },
                                        onEditTagClick = { viewModel.openTagEditor(currentSong) }
                                    )
                                }
                            }
                        }

                        uiState.songToEdit?.let { targetSong ->
                            com.otium.audio.ui.components.TagEditorSheet(
                                song = targetSong,
                                onSave = { title, artist, album ->
                                    viewModel.saveSongMetadata(targetSong.id, title, artist, album)
                                },
                                onDismiss = { viewModel.openTagEditor(null) }
                            )
                        }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        enableHighRefreshRate()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableHighRefreshRate()
    }

    override fun onResume() {
        super.onResume()
        VisualizerBridge.isUiVisible = true
        enableHighRefreshRate()
        // The user may have granted the permission from system settings while the
        // app was backgrounded; without this the library stays empty forever.
        if (hasRequiredAudioPermission(this)) viewModel.onPermissionGranted()
    }

    override fun onPause() {
        super.onPause()
        VisualizerBridge.isUiVisible = false
    }

    private fun enableHighRefreshRate() {
        try {
            val targetDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    window.decorView.display ?: display
                } catch (_: Throwable) {
                    window.decorView.display
                }
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return

            val modes = targetDisplay.supportedModes ?: emptyArray()
            val highest = modes.maxByOrNull { it.refreshRate }
            if (highest != null && highest.refreshRate >= 85f) {
                val lp = window.attributes
                var changed = false
                if (lp.preferredDisplayModeId != highest.modeId) {
                    lp.preferredDisplayModeId = highest.modeId
                    changed = true
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (lp.preferredRefreshRate != highest.refreshRate) {
                        lp.preferredRefreshRate = highest.refreshRate
                        changed = true
                    }
                }
                if (changed) {
                    window.attributes = lp
                }
            }
        } catch (_: Throwable) {
            // Graceful fallback if device vendor locks display attributes
        }
    }

    private fun hasRequiredAudioPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }
}
