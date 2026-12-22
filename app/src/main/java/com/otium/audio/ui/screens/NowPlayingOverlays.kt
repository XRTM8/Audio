package com.otium.audio.ui.screens

import android.content.Context
import androidx.compose.runtime.Composable
import com.otium.audio.data.model.Song
import com.otium.audio.playback.EqualizerState
import com.otium.audio.playback.SleepTimerState
import com.otium.audio.ui.components.EqualizerSheet
import com.otium.audio.ui.components.QueueSheet
import com.otium.audio.ui.components.SleepTimerDialog
import com.otium.audio.ui.components.nowplaying.AudioInspectorDialog
import com.otium.audio.ui.components.nowplaying.NowPlayingMoreSheet
import com.otium.audio.ui.components.nowplaying.NowPlayingSpeedDialog

@Composable
internal fun NowPlayingOverlaysHost(
    context: Context,
    song: Song,
    isPlaying: Boolean,
    showLyrics: Boolean,
    playbackSpeed: Float,
    equalizerState: EqualizerState,
    queue: List<Song>,
    sleepTimerState: SleepTimerState,
    audioSpecs: String?,
    showMoreSheet: Boolean,
    showSpeedDialog: Boolean,
    showAudioInspector: Boolean,
    showEqualizer: Boolean,
    showQueue: Boolean,
    showSleepTimer: Boolean,
    onDismissMore: () -> Unit,
    onToggleLyrics: () -> Unit,
    onOpenSpeedDialog: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenQueue: () -> Unit,
    onEditTagClick: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onDismissSpeed: () -> Unit,
    onDismissInspector: () -> Unit,
    onToggleEqualizer: (Boolean) -> Unit,
    onEqualizerBandChange: (Short, Float) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onEqualizerPresetSelected: (String) -> Unit,
    onPreAmpChange: (Float) -> Unit,
    onToggleAutoPreAmp: (Boolean) -> Unit,
    onReverbChange: (Int) -> Unit,
    onReverbPresetChange: (String) -> Unit,
    onChorusChange: (Int) -> Unit,
    onClarityChange: (Int) -> Unit,
    onToggleCrossfeed: (Boolean) -> Unit,
    onDismissEqualizer: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onClearQueue: (() -> Unit)?,
    onSaveQueueAsPlaylist: ((String) -> Unit)?,
    onDismissQueue: () -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onStartSleepEndOfTrack: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    onAddSleepMinutes: ((Int) -> Unit)?,
    onDismissSleepTimer: () -> Unit
) {
    if (showMoreSheet) {
        NowPlayingMoreSheet(
            context = context,
            showLyrics = showLyrics,
            playbackSpeed = playbackSpeed,
            sleepTimerState = sleepTimerState,
            queueSize = queue.size,
            onToggleLyrics = onToggleLyrics,
            onOpenSpeedDialog = onOpenSpeedDialog,
            onOpenSleepTimer = onOpenSleepTimer,
            onOpenQueue = onOpenQueue,
            onEditTagClick = onEditTagClick,
            onDismiss = onDismissMore
        )
    }

    if (showSpeedDialog) {
        NowPlayingSpeedDialog(
            playbackSpeed = playbackSpeed,
            onSetPlaybackSpeed = onSetPlaybackSpeed,
            onDismiss = onDismissSpeed
        )
    }

    if (showAudioInspector) {
        AudioInspectorDialog(
            song = song,
            audioSpecs = audioSpecs,
            onDismiss = onDismissInspector
        )
    }

    if (showEqualizer) {
        EqualizerSheet(
            state = equalizerState,
            isPlaying = isPlaying,
            onToggleEnabled = onToggleEqualizer,
            onBandLevelChange = onEqualizerBandChange,
            onBassBoostChange = onBassBoostChange,
            onVirtualizerChange = onVirtualizerChange,
            onPresetSelected = onEqualizerPresetSelected,
            onPreAmpChange = onPreAmpChange,
            onAutoPreAmpToggle = onToggleAutoPreAmp,
            onReverbChange = onReverbChange,
            onReverbPresetChange = onReverbPresetChange,
            onChorusChange = onChorusChange,
            onClarityChange = onClarityChange,
            onToggleCrossfeed = onToggleCrossfeed,
            onDismiss = onDismissEqualizer
        )
    }

    if (showQueue) {
        QueueSheet(
            queue = queue,
            currentSong = song,
            onPlayTrackAt = onPlayQueueIndex,
            onRemoveTrackAt = onRemoveQueueItem,
            onMoveTrack = onMoveQueueItem,
            onClearQueue = onClearQueue,
            onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
            onDismiss = onDismissQueue
        )
    }

    if (showSleepTimer) {
        SleepTimerDialog(
            state = sleepTimerState,
            onStartTimer = onStartSleepTimer,
            onStartEndOfTrack = onStartSleepEndOfTrack,
            onCancelTimer = onCancelSleepTimer,
            onAddMinutes = onAddSleepMinutes,
            onDismiss = onDismissSleepTimer
        )
    }
}
