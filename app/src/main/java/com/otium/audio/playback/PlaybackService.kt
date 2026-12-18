package com.otium.audio.playback

import android.app.PendingIntent
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothProfile
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.otium.audio.audio.dsp.OtiumAudioProcessor
import com.otium.audio.audio.dsp.VisualizerBridge
import com.otium.audio.OtiumApplication
import com.otium.audio.R
import com.otium.audio.ui.MainActivity
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private val serviceExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled coroutine error in PlaybackService", throwable)
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + serviceExceptionHandler)
    private val persistence by lazy { PlaybackPersistence(this) }
    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private var activeAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var servicePositionJob: Job? = null
    private var crossfadeJob: Job? = null
    private var isRebuildingPlayer = false

    private fun savePlaybackSession(sync: Boolean = false) {
        if (!::player.isInitialized) return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val index = player.currentMediaItemIndex
        persistence.savePosition(pos, sync = sync)
        if (index >= 0) {
            persistence.saveIndex(index, sync = sync)
        }
    }

    private val headsetReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (isInitialStickyBroadcast) return
            val action = intent?.action ?: return
            if (!persistence.isResumeOnHeadsetConnectEnabled()) return

            val shouldResume = when (action) {
                Intent.ACTION_HEADSET_PLUG -> intent.getIntExtra("state", 0) == 1
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED ->
                    intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) == BluetoothProfile.STATE_CONNECTED
                else -> false
            }

            if (shouldResume && ::player.isInitialized && !player.isPlaying && player.mediaItemCount > 0) {
                player.play()
            }
        }
    }

    companion object {
        const val NOTIFICATION_CHANNEL_ID = "otium_playback_channel"
        const val NOTIFICATION_ID = 1001
        private const val TAG = "PlaybackService"
        const val COMMAND_SET_SKIP_SILENCE = "com.otium.audio.SET_SKIP_SILENCE"
        const val EXTRA_SKIP_SILENCE = "extra_skip_silence"
        const val COMMAND_REBUILD_PLAYER = "com.otium.audio.REBUILD_PLAYER"
        const val COMMAND_TOGGLE_SHUFFLE = "com.otium.audio.TOGGLE_SHUFFLE"
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        initializePlayer()
        initializeMediaSession()
        setupNotificationProvider()

        runCatching {
            val filter = android.content.IntentFilter(Intent.ACTION_HEADSET_PLUG).apply {
                val hasBtPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    ContextCompat.checkSelfPermission(
                        this@PlaybackService,
                        android.Manifest.permission.BLUETOOTH_CONNECT
                    ) == PackageManager.PERMISSION_GRANTED
                if (hasBtPermission) {
                    addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                }
            }
            ContextCompat.registerReceiver(
                this,
                headsetReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        }
    }

    @OptIn(UnstableApi::class)
    private fun initializePlayer() {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setAllowedCapturePolicy(C.ALLOW_CAPTURE_BY_ALL)
            .build()

        // 32-Bit Float PCM Audiophile Audio Sink
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink? {
                val controller = (context.applicationContext as OtiumApplication).equalizerController
                val bufferSizeProvider = DefaultAudioTrackBufferSizeProvider.Builder()
                    .setMinPcmBufferDurationUs(150_000)
                    .setMaxPcmBufferDurationUs(1_500_000)
                    .build()

                val isFloatEnabled = persistence.isHiResFloatOutputEnabled()

                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(isFloatEnabled)
                    .setAudioTrackBufferSizeProvider(bufferSizeProvider)
                    .setAudioProcessorChain(
                        DefaultAudioSink.DefaultAudioProcessorChain(OtiumAudioProcessor(controller))
                    )
                    .build()
            }
        }.apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
        }

        // Instantaneous local audio playback buffer configuration.
        // bufferForPlaybackMs reduced to 100ms for immediate sub-frame audio playback response.
        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 10_000,
                /* maxBufferMs = */ 40_000,
                /* bufferForPlaybackMs = */ 100,
                /* bufferForPlaybackAfterRebufferMs = */ 500
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .setBackBuffer(/* backBufferMs = */ 10_000, /* retainBackBufferFromKeyframe = */ true)
            .build()

        player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setLoadControl(loadControl)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .setPauseAtEndOfMediaItems(false)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_OFF
                shuffleModeEnabled = false
                skipSilenceEnabled = persistence.isSkipSilenceEnabled()
                addListener(PlayerEventListener())
            }

        // Bind initial audio session immediately if already available
        val initialSessionId = player.audioSessionId
        if (initialSessionId > 0 && initialSessionId != C.AUDIO_SESSION_ID_UNSET) {
            openSystemAudioEffectSession(initialSessionId)
        }
    }

    @OptIn(UnstableApi::class)
    private fun initializeMediaSession() {
        val activityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(com.otium.audio.ui.widget.OtiumAppWidgetProvider.EXTRA_OPEN_NOW_PLAYING, true)
        }
        val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            activityIntent,
            pendingIntentFlags
        )

        val shuffleButton = androidx.media3.session.CommandButton.Builder()
            .setDisplayName(getString(R.string.shuffle))
            .setIconResId(R.drawable.ic_otium_notif)
            .setSessionCommand(SessionCommand(COMMAND_TOGGLE_SHUFFLE, Bundle.EMPTY))
            .build()

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(CustomMediaSessionCallback())
            .setCustomLayout(listOf(shuffleButton))
            .build()
    }

    @OptIn(UnstableApi::class)
    private fun setupNotificationProvider() {
        createNotificationChannel()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(NOTIFICATION_CHANNEL_ID)
            .setChannelName(R.string.playback_notification_channel_name)
            .setNotificationId(NOTIFICATION_ID)
            .build().apply {
                setSmallIcon(R.drawable.ic_otium_notif)
            }

        setMediaNotificationProvider(notificationProvider)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.playback_notification_channel_name),
                android.app.NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Otium Audio playback controls"
                setShowBadge(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            val manager = getSystemService(android.app.NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == com.otium.audio.ui.widget.OtiumAppWidgetProvider.ACTION_PLAY_PAUSE ||
            action == com.otium.audio.ui.widget.OtiumAppWidgetProvider.ACTION_SKIP_NEXT ||
            action == com.otium.audio.ui.widget.OtiumAppWidgetProvider.ACTION_SKIP_PREVIOUS
        ) {
            ensureForegroundForWidgetStart()
            if (player.mediaItemCount == 0) {
                restoreAndHandleWidgetAction(action)
            } else {
                handleWidgetAction(action)
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun ensureForegroundForWidgetStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                createNotificationChannel()
                val notification = androidx.core.app.NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_otium_notif)
                    .setContentTitle(getString(R.string.app_name))
                    .setPriority(androidx.core.app.NotificationCompat.PRIORITY_LOW)
                    .setSilent(true)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }
        }
    }

    private fun handleWidgetAction(action: String) {
        when (action) {
            com.otium.audio.ui.widget.OtiumAppWidgetProvider.ACTION_PLAY_PAUSE -> {
                if (player.isPlaying) player.pause() else player.play()
            }
            com.otium.audio.ui.widget.OtiumAppWidgetProvider.ACTION_SKIP_NEXT -> {
                if (player.hasNextMediaItem()) player.seekToNextMediaItem()
            }
            com.otium.audio.ui.widget.OtiumAppWidgetProvider.ACTION_SKIP_PREVIOUS -> {
                if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
            }
        }
    }

    private fun restoreAndHandleWidgetAction(action: String) {
        serviceScope.launch {
            val session = withContext(Dispatchers.IO) { persistence.load() }
            if (session == null || session.songIds.isEmpty()) {
                withContext(Dispatchers.Main) { stopSelf() }
                return@launch
            }
            val app = application as? OtiumApplication ?: return@launch
            val songs = withContext(Dispatchers.IO) { app.repository.getAllSongsFlow().first() }
            val songMap = songs.associateBy { it.id }
            val restored = session.songIds.mapNotNull { songMap[it] }
            if (restored.isEmpty()) {
                withContext(Dispatchers.Main) { stopSelf() }
                return@launch
            }
            val mediaItems = restored.map { it.toMediaItem() }
            val targetIdx = session.index.coerceIn(0, mediaItems.lastIndex)
            withContext(Dispatchers.Main) {
                player.setMediaItems(mediaItems, targetIdx, session.positionMs.coerceAtLeast(0L))
                player.prepare()
                handleWidgetAction(action)
            }
        }
    }

    private fun updateWidgetState() {
        val currentMediaItem = player.currentMediaItem
        val song = currentMediaItem?.let { item ->
            val metadata = item.mediaMetadata
            com.otium.audio.data.model.Song(
                id = item.mediaId.toLongOrNull() ?: 0L,
                title = metadata.title?.toString() ?: "Unknown Track",
                artist = metadata.artist?.toString() ?: "Unknown Artist",
                album = metadata.albumTitle?.toString() ?: "Unknown Album",
                durationMs = player.duration.coerceAtLeast(0L),
                contentUri = item.requestMetadata.mediaUri ?: android.net.Uri.EMPTY,
                albumArtUri = metadata.artworkUri ?: android.net.Uri.EMPTY,
                size = 0L,
                relativePath = "",
                dateAdded = 0L
            )
        }
        val duration = player.duration.coerceAtLeast(0L)
        val progressPercent = if (duration > 0L) {
            ((player.currentPosition.coerceAtLeast(0L) * 100L) / duration).toInt().coerceIn(0, 100)
        } else 0
        com.otium.audio.ui.widget.OtiumAppWidgetProvider.updateWidget(
            context = this,
            song = song,
            isPlaying = player.isPlaying,
            progressPercent = progressPercent
        )
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        savePlaybackSession(sync = true)
        val activePlayer = mediaSession?.player
        if (activePlayer == null || !activePlayer.isPlaying || !activePlayer.playWhenReady || activePlayer.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        savePlaybackSession(sync = true)
        servicePositionJob?.cancel()
        servicePositionJob = null
        crossfadeJob?.cancel()
        crossfadeJob = null
        runCatching { unregisterReceiver(headsetReceiver) }
        VisualizerBridge.stopWorker()
        serviceScope.cancel()
        closeSystemAudioEffectSession(activeAudioSessionId)
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private fun openSystemAudioEffectSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == C.AUDIO_SESSION_ID_UNSET) return
        activeAudioSessionId = audioSessionId

        Log.i(TAG, "Opening AudioEffect session: $audioSessionId")

        // 1. Bind internal Equalizer engine
        try {
            (application as? com.otium.audio.OtiumApplication)?.equalizerController?.bindAudioSession(audioSessionId)
        } catch (e: Throwable) {
            Log.w(TAG, "Error binding internal equalizer session: ${e.message}")
        }

        // 2. Broadcast to system DSP (Dolby Atmos, Dirac, Sony Sound, etc.)
        try {
            val intent = Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            }
            sendBroadcast(intent)
        } catch (e: Throwable) {
            Log.w(TAG, "Error broadcasting ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION", e)
        }
    }

    private fun closeSystemAudioEffectSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == C.AUDIO_SESSION_ID_UNSET) return

        try {
            val intent = Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            }
            sendBroadcast(intent)
        } catch (e: Throwable) {
            Log.w(TAG, "Error broadcasting ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION", e)
        }
        activeAudioSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    private inner class PlayerEventListener : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (audioSessionId > 0 && audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                if (activeAudioSessionId != audioSessionId) {
                    closeSystemAudioEffectSession(activeAudioSessionId)
                }
                openSystemAudioEffectSession(audioSessionId)
            }
        }

        private var consecutiveErrors = 0
        private var lastRecordedHistoryId: Long? = null

        private fun recordHistoryIfPlaying(mediaItem: MediaItem? = player.currentMediaItem) {
            val songId = mediaItem?.mediaId?.toLongOrNull() ?: return
            if (songId <= 0L || songId == lastRecordedHistoryId) return
            lastRecordedHistoryId = songId
            val app = application as? OtiumApplication ?: return
            serviceScope.launch(Dispatchers.IO) {
                runCatching { app.repository.recordHistory(songId) }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            super.onPlaybackStateChanged(playbackState)
            if (playbackState == Player.STATE_READY && player.isPlaying) {
                consecutiveErrors = 0
            }
            val currentId = player.audioSessionId
            if (currentId > 0 && currentId != C.AUDIO_SESSION_ID_UNSET && currentId != activeAudioSessionId) {
                openSystemAudioEffectSession(currentId)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            super.onIsPlayingChanged(isPlaying)
            if (isPlaying) {
                consecutiveErrors = 0
                recordHistoryIfPlaying()
                VisualizerBridge.startWorker(serviceScope)
                servicePositionJob?.cancel()
                servicePositionJob = serviceScope.launch(Dispatchers.Main) {
                    var lastSaveMs = android.os.SystemClock.uptimeMillis()
                    while (isActive) {
                        val cfSec = persistence.getCrossfadeSeconds()
                        val delayMs = if (cfSec > 0) 200L else 2000L
                        delay(delayMs)
                        if (!::player.isInitialized || !player.isPlaying) continue

                        val pos = player.currentPosition.coerceAtLeast(0L)
                        val now = android.os.SystemClock.uptimeMillis()
                        if (now - lastSaveMs >= 15_000L) {
                            lastSaveMs = now
                            serviceScope.launch(Dispatchers.IO) {
                                persistence.savePosition(pos)
                            }
                        }

                        if (cfSec > 0 && player.hasNextMediaItem()) {
                            val dur = player.duration
                            val cfWindowMs = cfSec * 1000L
                            if (dur > cfWindowMs * 2 && pos > 0) {
                                val remaining = dur - pos
                                if (remaining in 1..cfWindowMs) {
                                    val vol = (remaining.toFloat() / cfWindowMs.toFloat()).coerceIn(0.12f, 1.0f)
                                    player.volume = vol
                                } else if (player.volume < 0.99f && pos > cfWindowMs) {
                                    player.volume = 1.0f
                                }
                            }
                        }
                    }
                }
            } else {
                VisualizerBridge.stopWorker()
                servicePositionJob?.cancel()
                servicePositionJob = null
                savePlaybackSession(sync = true)
            }
            updateWidgetState()
            val currentId = player.audioSessionId
            if (currentId > 0 && currentId != C.AUDIO_SESSION_ID_UNSET && currentId != activeAudioSessionId) {
                openSystemAudioEffectSession(currentId)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            super.onMediaItemTransition(mediaItem, reason)
            savePlaybackSession(sync = false)
            updateWidgetState()
            if (player.isPlaying || player.playWhenReady) {
                recordHistoryIfPlaying(mediaItem)
            }
            val cfSec = persistence.getCrossfadeSeconds()
            if (cfSec > 0 && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                crossfadeJob?.cancel()
                crossfadeJob = serviceScope.launch(Dispatchers.Main) {
                    val steps = 10
                    val totalInMs = (cfSec * 500L).coerceIn(400L, 3000L)
                    val stepDelay = totalInMs / steps
                    for (i in 1..steps) {
                        if (!::player.isInitialized) break
                        player.volume = (0.15f + 0.85f * (i / steps.toFloat())).coerceIn(0f, 1f)
                        delay(stepDelay)
                    }
                    if (::player.isInitialized) player.volume = 1.0f
                }
            } else if (::player.isInitialized && player.volume < 1.0f) {
                player.volume = 1.0f
            }
            val currentId = player.audioSessionId
            if (currentId > 0 && currentId != C.AUDIO_SESSION_ID_UNSET && currentId != activeAudioSessionId) {
                openSystemAudioEffectSession(currentId)
            }
        }

        @OptIn(UnstableApi::class)
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            super.onPlayerError(error)
            Log.e(TAG, "playback failed: ${error.errorCodeName}", error)

            // AudioTrack init fallback: rebuild ExoPlayer + AudioSink with 16-bit PCM
            if (!isRebuildingPlayer &&
                persistence.isHiResFloatOutputEnabled() &&
                (error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                 error.errorCodeName.contains("AUDIO_TRACK", ignoreCase = true))
            ) {
                Log.w(TAG, "Disabling Hi-Res Float output and rebuilding AudioSink")
                persistence.saveHiResFloatOutput(false)
                rebuildPlayer(autoPlay = true)
                return
            }

            consecutiveErrors++
            if (consecutiveErrors < 2 && player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
                player.play()
            } else {
                consecutiveErrors = 0
                player.pause()
            }
        }
    }

    private inner class CustomMediaSessionCallback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val updatedMediaItems = mediaItems.map { item ->
                if (item.localConfiguration?.uri != null) {
                    item
                } else {
                    val resolvedUri = item.requestMetadata.mediaUri
                        ?: ContentUris.withAppendedId(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            item.mediaId.toLongOrNull() ?: 0L
                        )

                    item.buildUpon()
                        .setUri(resolvedUri)
                        .setRequestMetadata(
                            MediaItem.RequestMetadata.Builder()
                                .setMediaUri(resolvedUri)
                                .build()
                        )
                        .build()
                }
            }.toMutableList()
            return Futures.immediateFuture(updatedMediaItems)
        }

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val connectionResult = super.onConnect(session, controller)
            val sessionCommands = connectionResult.availableSessionCommands.buildUpon()
                .add(SessionCommand(COMMAND_SET_SKIP_SILENCE, Bundle.EMPTY))
                .add(SessionCommand(COMMAND_REBUILD_PLAYER, Bundle.EMPTY))
                .add(SessionCommand(COMMAND_TOGGLE_SHUFFLE, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == COMMAND_TOGGLE_SHUFFLE) {
                player.shuffleModeEnabled = !player.shuffleModeEnabled
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (controller.packageName != packageName) {
                return Futures.immediateFuture(
                    SessionResult(androidx.media3.session.SessionError.ERROR_PERMISSION_DENIED)
                )
            }
            when (customCommand.customAction) {
                COMMAND_SET_SKIP_SILENCE -> {
                    val enabled = args.getBoolean(EXTRA_SKIP_SILENCE, false)
                    player.skipSilenceEnabled = enabled
                    persistence.saveSkipSilence(enabled)
                }
                COMMAND_REBUILD_PLAYER -> {
                    rebuildPlayer(autoPlay = player.isPlaying)
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    @OptIn(UnstableApi::class)
    private fun rebuildPlayer(autoPlay: Boolean) {
        if (isRebuildingPlayer) return
        isRebuildingPlayer = true
        val savedItems = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
        val savedIndex = player.currentMediaItemIndex.coerceAtLeast(0)
        val savedPos = player.currentPosition.coerceAtLeast(0L)
        val savedRepeat = player.repeatMode
        val savedShuffle = player.shuffleModeEnabled
        val savedParams = player.playbackParameters

        closeSystemAudioEffectSession(activeAudioSessionId)
        player.release()
        initializePlayer()
        player.repeatMode = savedRepeat
        player.shuffleModeEnabled = savedShuffle
        player.playbackParameters = savedParams
        if (savedItems.isNotEmpty()) {
            player.setMediaItems(savedItems, savedIndex.coerceIn(0, savedItems.lastIndex), savedPos)
            player.prepare()
            if (autoPlay) player.play()
        }
        mediaSession?.player = player
        isRebuildingPlayer = false
    }
}
