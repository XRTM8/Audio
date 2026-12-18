package com.otium.audio.ui.screens

import androidx.compose.animation.animateColorAsState
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.absoluteValue

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.otium.audio.R
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import com.otium.audio.ui.theme.AmbientBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import com.otium.audio.ui.actions.PlaybackActions
import com.otium.audio.ui.actions.EqualizerActions
import com.otium.audio.ui.actions.QueueActions
import com.otium.audio.ui.actions.SleepTimerActions
import com.otium.audio.ui.components.nowplaying.NowPlayingTopBar
import com.otium.audio.ui.components.nowplaying.NowPlayingControls

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import androidx.compose.runtime.collectAsState
import com.otium.audio.audio.dsp.AudioMetadataHelper
import com.otium.audio.data.lyrics.LyricsLoadState
import com.otium.audio.data.lyrics.LyricsRepository
import com.otium.audio.data.lyrics.TrackLyrics
import com.otium.audio.data.model.Song
import com.otium.audio.playback.EqualizerState
import com.otium.audio.playback.SleepTimerState
import com.otium.audio.ui.components.EqualizerSheet
import com.otium.audio.ui.components.LyricsSheet
import com.otium.audio.ui.components.QueueSheet
import com.otium.audio.ui.components.SleepTimerDialog
import com.otium.audio.ui.components.nowplaying.AudiophileVinylCover
import com.otium.audio.ui.components.nowplaying.AudioInspectorDialog
import com.otium.audio.ui.components.nowplaying.NowPlayingMoreSheet
import com.otium.audio.ui.components.nowplaying.NowPlayingSpeedDialog
import com.otium.audio.ui.components.TrackSlider
import com.otium.audio.ui.theme.AccentGold
import com.otium.audio.ui.theme.AccentGoldDim
import com.otium.audio.ui.theme.AccentGoldLight
import com.otium.audio.ui.theme.DarkCardBorder
import com.otium.audio.ui.theme.DarkSurface
import com.otium.audio.ui.theme.DarkSurfaceContainer
import com.otium.audio.ui.theme.DarkSheetBackground
import com.otium.audio.ui.theme.DarkSheetScrim
import com.otium.audio.ui.theme.DarkSurfaceElevated
import com.otium.audio.ui.theme.DarkSurfaceVariant
import com.otium.audio.ui.theme.LocalOtiumColors
import com.otium.audio.ui.theme.ErrorRed
import com.otium.audio.ui.theme.TextPrimary
import com.otium.audio.ui.theme.TextSecondary
import com.otium.audio.ui.theme.TextTertiary
import com.otium.audio.ui.theme.rememberTrackColors
import com.otium.audio.ui.theme.sharedArtwork
import kotlinx.coroutines.launch
import kotlin.math.abs


@Composable
fun NowPlayingScreen(
    song: Song,
    isPlaying: Boolean,
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    repeatMode: Int,
    isShuffleEnabled: Boolean,
    playbackSpeed: Float,
    equalizerState: EqualizerState,
    queue: List<Song>,
    sleepTimerState: SleepTimerState,
    playbackActions: PlaybackActions,
    equalizerActions: EqualizerActions,
    queueActions: QueueActions,
    sleepTimerActions: SleepTimerActions,
    onCollapse: () -> Unit,
    onEditTagClick: () -> Unit,
    waveformPeaksFlow: StateFlow<FloatArray?>? = null,
    modifier: Modifier = Modifier
) = NowPlayingScreen(
    song = song,
    isPlaying = isPlaying,
    positionFlow = positionFlow,
    durationMs = durationMs,
    repeatMode = repeatMode,
    isShuffleEnabled = isShuffleEnabled,
    playbackSpeed = playbackSpeed,
    equalizerState = equalizerState,
    queue = queue,
    sleepTimerState = sleepTimerState,
    onCollapse = onCollapse,
    onPlayPause = playbackActions.onPlayPause,
    onSeekTo = playbackActions.onSeekTo,
    onSeekBy = playbackActions.onSeekBy,
    onSkipNext = playbackActions.onSkipNext,
    onSkipPrevious = playbackActions.onSkipPrevious,
    onToggleRepeat = playbackActions.onToggleRepeat,
    onToggleShuffle = playbackActions.onToggleShuffle,
    onToggleFavorite = { playbackActions.onToggleFavorite(song) },
    onSetPlaybackSpeed = playbackActions.onSetPlaybackSpeed,
    onToggleEqualizer = equalizerActions.onToggle,
    onEqualizerBandChange = equalizerActions.onBandLevelChange,
    onBassBoostChange = equalizerActions.onBassBoostChange,
    onVirtualizerChange = equalizerActions.onVirtualizerChange,
    onEqualizerPresetSelected = equalizerActions.onPresetSelected,
    onPreAmpChange = equalizerActions.onPreAmpChange,
    onToggleAutoPreAmp = equalizerActions.onToggleAutoPreAmp,
    onReverbChange = equalizerActions.onReverbChange,
    onReverbPresetChange = equalizerActions.onReverbPresetChange,
    onChorusChange = equalizerActions.onChorusChange,
    onClarityChange = equalizerActions.onClarityChange,
    onToggleCrossfeed = equalizerActions.onToggleCrossfeed,
    onPlayQueueIndex = queueActions.onPlayQueueIndex,
    onRemoveQueueItem = queueActions.onRemoveQueueItem,
    onMoveQueueItem = queueActions.onMoveQueueItem,
    onClearQueue = queueActions.onClearQueue,
    onSaveQueueAsPlaylist = queueActions.onSaveQueueAsPlaylist,
    onStartSleepTimer = sleepTimerActions.onStartTimer,
    onStartSleepEndOfTrack = sleepTimerActions.onStartEndOfTrack,
    onCancelSleepTimer = sleepTimerActions.onCancelTimer,
    onAddSleepMinutes = sleepTimerActions.onAddMinutes,
    onEditTagClick = onEditTagClick,
    waveformPeaksFlow = waveformPeaksFlow,
    modifier = modifier
)

enum class PlayerDeckStyle { CARD, VINYL, POSTER }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen(
    song: Song,
    isPlaying: Boolean,
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    repeatMode: Int,
    isShuffleEnabled: Boolean,
    playbackSpeed: Float,
    equalizerState: EqualizerState,
    queue: List<Song> = emptyList(),
    sleepTimerState: SleepTimerState = SleepTimerState(),
    onCollapse: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit = {},
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onToggleEqualizer: (Boolean) -> Unit,
    onEqualizerBandChange: (Short, Float) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onEqualizerPresetSelected: (String) -> Unit,
    onPreAmpChange: (Float) -> Unit = {},
    onToggleAutoPreAmp: (Boolean) -> Unit = {},
    onReverbChange: (Int) -> Unit = {},
    onReverbPresetChange: (String) -> Unit = {},
    onChorusChange: (Int) -> Unit = {},
    onClarityChange: (Int) -> Unit = {},
    onToggleCrossfeed: (Boolean) -> Unit = {},
    onPlayQueueIndex: (Int) -> Unit = {},
    onRemoveQueueItem: (Int) -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onClearQueue: (() -> Unit)? = null,
    onSaveQueueAsPlaylist: ((String) -> Unit)? = null,
    onStartSleepTimer: (Int) -> Unit = {},
    onStartSleepEndOfTrack: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    onAddSleepMinutes: ((Int) -> Unit)? = null,
    onEditTagClick: () -> Unit = {},
    waveformPeaksFlow: StateFlow<FloatArray?>? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // Dynamic Palette extracted from album art
    val trackColors = rememberTrackColors(context, song.albumArtUri)
    val animatedDominant by animateColorAsState(trackColors.dominant, tween(600), label = "dom")

    // A slow halo behind the cover. It deepens while playing and settles when paused,
    // which is the whole animation budget: one float, one curve, no loops of effects.
    val reduceMotion = com.otium.audio.ui.theme.rememberReduceMotionEnabled()
    val haloState = if (isPlaying && !reduceMotion) {
        val haloTransition = rememberInfiniteTransition(label = "halo")
        haloTransition.animateFloat(
            initialValue = 0.10f,
            targetValue = 0.28f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "halo_alpha"
        )
    } else {
        remember { mutableFloatStateOf(0.08f) }
    }
    val animatedVibrant  by animateColorAsState(trackColors.vibrant,  tween(600), label = "vib")
    val haloBrush = remember(animatedVibrant) {
        androidx.compose.ui.graphics.Brush.radialGradient(
            colors = listOf(
                animatedVibrant.copy(alpha = 0.50f),
                animatedVibrant.copy(alpha = 0.18f),
                androidx.compose.ui.graphics.Color.Transparent
            )
        )
    }

    // State for Sheets & Overlays
    var showMoreSheet   by remember { mutableStateOf(false) }
    var showLyrics      by remember { mutableStateOf(false) }
    var showEqualizer   by remember { mutableStateOf(false) }
    var showQueue       by remember { mutableStateOf(false) }
    var showSleepTimer  by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showAudioInspector by remember { mutableStateOf(false) }
    var deckStyle       by rememberSaveable { mutableStateOf(PlayerDeckStyle.CARD) }
    val isVinylMode     = deckStyle == PlayerDeckStyle.VINYL

    val vinylRotation = remember { Animatable(0f) }
    LaunchedEffect(isVinylMode, isPlaying, reduceMotion) {
        if (isVinylMode && isPlaying && !reduceMotion) {
            while (true) {
                val target = vinylRotation.value + 360f
                vinylRotation.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 12000, easing = LinearEasing)
                )
                vinylRotation.snapTo(vinylRotation.value % 360f)
            }
        }
    }

    var lyricsState by remember { mutableStateOf<LyricsLoadState>(LyricsLoadState.Idle) }
    LaunchedEffect(song.relativePath, song.id, showLyrics) {
        val offline = LyricsRepository.loadOffline(song)
        if (offline != null) {
            lyricsState = LyricsLoadState.Loaded(offline)
            return@LaunchedEffect
        }
        if (showLyrics) {
            lyricsState = LyricsLoadState.Loading
            lyricsState = LyricsRepository.loadFull(context, song)
        } else {
            lyricsState = LyricsLoadState.Idle
        }
    }

    var audioSpecs by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(song.relativePath) {
        audioSpecs = withContext(Dispatchers.IO) {
            val meta = AudioMetadataHelper.readAudioMetadata(song.relativePath)
            if (meta != null && meta.sampleRate > 0) {
                val khz = String.format(java.util.Locale.US, "%.1f kHz", meta.sampleRate / 1000f)
                val kbps = if (meta.bitrate > 0) "${meta.bitrate} kbps" else null
                listOfNotNull(meta.format, khz, kbps).joinToString("  •  ")
            } else {
                null
            }
        }
    }

    val dragY = remember { Animatable(0f) }

    val playlist = remember(queue, song) {
        if (queue.isNotEmpty()) queue else listOf(song)
    }
    val currentTrackIndex = remember(playlist, song.id) {
        playlist.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
    }

    val safeInitialPage = currentTrackIndex.coerceIn(0, (playlist.size - 1).coerceAtLeast(0))
    val pagerState = key(playlist.size) {
        rememberPagerState(initialPage = safeInitialPage) {
            playlist.size.coerceAtLeast(1)
        }
    }

    val fastSnapFlingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        snapAnimationSpec = spring(
            stiffness = Spring.StiffnessHigh,
            dampingRatio = Spring.DampingRatioNoBouncy
        )
    )

    // External change (e.g. skip next/prev buttons, queue sheet tap, or track completion)
    LaunchedEffect(currentTrackIndex) {
        if (currentTrackIndex in playlist.indices &&
            pagerState.currentPage != currentTrackIndex &&
            !pagerState.isScrollInProgress
        ) {
            runCatching {
                pagerState.scrollToPage(currentTrackIndex)
            }
        }
    }

    // Gesture settlement on a new page -> switch track immediately only after active user swipe
    LaunchedEffect(pagerState) {
        var wasScrolling = false
        snapshotFlow { pagerState.isScrollInProgress to pagerState.settledPage }
            .collect { (isScrolling, settledPage) ->
                if (isScrolling) {
                    wasScrolling = true
                } else if (wasScrolling) {
                    wasScrolling = false
                    if (playlist.isNotEmpty() &&
                        settledPage in playlist.indices &&
                        playlist[settledPage].id != song.id
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        runCatching {
                            onPlayQueueIndex(settledPage)
                        }
                    }
                }
            }
    }

    val playBtnScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.93f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "play_scale"
    )

    val playStateArtScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.88f,
        animationSpec = com.otium.audio.ui.theme.OtiumMotion.ArtworkSpring,
        label = "art_play_scale"
    )

    val artShadowElevation by animateDpAsState(
        targetValue = if (isPlaying) 20.dp else 6.dp,
        animationSpec = spring(
            stiffness = Spring.StiffnessMediumLow,
            dampingRatio = Spring.DampingRatioNoBouncy
        ),
        label = "art_shadow_elevation"
    )

    val screenHeightPx = with(density) {
        context.resources.displayMetrics.heightPixels.toFloat()
    }
    val dismissThreshold = with(density) { 68.dp.toPx() }

    // Always reset drag offset clean to 0 when entering composition or when song changes
    LaunchedEffect(Unit) {
        dragY.snapTo(0f)
    }

    LaunchedEffect(song.id) {
        runCatching { dragY.snapTo(0f) }
        if (currentTrackIndex in playlist.indices && pagerState.currentPage != currentTrackIndex) {
            runCatching { pagerState.scrollToPage(currentTrackIndex) }
        }
    }

    fun triggerDismiss() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onCollapse()
    }

    val verticalDraggableState = rememberDraggableState { delta ->
        val newY = (dragY.value + delta).coerceAtLeast(0f)
        scope.launch { dragY.snapTo(newY) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = dragY.value
            }
            .draggable(
                state = verticalDraggableState,
                orientation = Orientation.Vertical,
                onDragStopped = { velocity ->
                    if (dragY.value > dismissThreshold || velocity > 750f) {
                        triggerDismiss()
                        scope.launch {
                            dragY.snapTo(0f)
                        }
                    } else {
                        scope.launch {
                            dragY.animateTo(
                                targetValue = 0f,
                                initialVelocity = velocity,
                                animationSpec = spring(
                                    stiffness = Spring.StiffnessMedium,
                                    dampingRatio = Spring.DampingRatioNoBouncy
                                )
                            )
                        }
                    }
                }
            )
            .background(AmbientBackdrop)
    ) {
            // Live Blurred Artwork Backdrop (Opentune / Apple Music atmospheric depth)
            if (song.albumArtUri != android.net.Uri.EMPTY) {
                val backdropReq = remember(song.albumArtUri) {
                    ImageRequest.Builder(context)
                        .data(song.albumArtUri)
                        .size(160, 160)
                        .crossfade(true)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .build()
                }
                AsyncImage(
                    model = backdropReq,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                                Modifier.blur(64.dp)
                            } else {
                                Modifier
                            }
                        )
                        .graphicsLayer { alpha = 0.42f }
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                animatedDominant.copy(alpha = 0.42f),
                                Color.Black.copy(alpha = 0.58f),
                                Color.Black.copy(alpha = 0.86f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val isDark = LocalOtiumColors.current.isDark
                // Centered tactile swipe-down pull bar
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 6.dp)
                        .size(width = 44.dp, height = 4.5.dp)
                        .clip(CircleShape)
                        .background(if (isDark) Color(0x44FFFFFF) else Color(0x30000000))
                        .clickable { triggerDismiss() }
                )

                NowPlayingTopBar(
                    audioFormatBadge = song.audioFormatBadge,
                    isFavorite = song.isFavorite,
                    isEqualizerEnabled = equalizerState.isEnabled,
                    onCollapse = ::triggerDismiss,
                    onToggleFavorite = onToggleFavorite,
                    onOpenEqualizer = { showEqualizer = true },
                    onOpenMore = { showMoreSheet = true },
                    onCycleDeckStyle = {
                        deckStyle = when (deckStyle) {
                            PlayerDeckStyle.CARD -> PlayerDeckStyle.VINYL
                            PlayerDeckStyle.VINYL -> PlayerDeckStyle.POSTER
                            PlayerDeckStyle.POSTER -> PlayerDeckStyle.CARD
                        }
                    },
                    haptic = haptic
                )

                // ── Cinematic Artwork HorizontalPager Carousel ───────────────
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = showLyrics,
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(200)) },
                        label = "art_lyrics"
                    ) { isLyricsMode ->
                        if (isLyricsMode) {
                            val currentLyrics = (lyricsState as? LyricsLoadState.Loaded)?.lyrics ?: TrackLyrics()
                            val isLyricsLoading = lyricsState is LyricsLoadState.Loading
                            Box(modifier = Modifier.padding(horizontal = 24.dp)) {
                                LyricsSheet(
                                    lyrics = currentLyrics,
                                    positionFlow = positionFlow,
                                    onSeekTo = onSeekTo,
                                    activeColor = animatedVibrant,
                                    isLoading = isLyricsLoading,
                                    songTitle = song.displayTitle,
                                    artistName = song.artist,
                                    onShareLyric = { quote ->
                                        com.otium.audio.data.lyrics.LyricCardExporter.shareLyricCard(
                                            context = context,
                                            quote = quote,
                                            songTitle = song.displayTitle,
                                            artistName = song.artist,
                                            accentArgb = animatedVibrant.toArgb()
                                        )
                                    }
                                )
                            }
                        } else {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                HorizontalPager(
                                    state = pagerState,
                                    userScrollEnabled = playlist.size > 1,
                                    flingBehavior = fastSnapFlingBehavior,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(),
                                    contentPadding = PaddingValues(horizontal = 28.dp),
                                    pageSpacing = 14.dp,
                                    beyondViewportPageCount = 1,
                                    key = { page ->
                                        if (page in playlist.indices) "${playlist[page].id}_$page" else "$page"
                                    }
                                ) { page ->
                                    val pageSong = playlist.getOrElse(page) { song }

                                    val pageCoverRequest = remember(pageSong.albumArtUri) {
                                        ImageRequest.Builder(context)
                                            .data(pageSong.albumArtUri)
                                            .size(384, 384)
                                            .bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
                                            .allowHardware(true)
                                            .crossfade(false)
                                            .memoryCachePolicy(CachePolicy.ENABLED)
                                            .diskCachePolicy(CachePolicy.ENABLED)
                                            .build()
                                    }

                                    BoxWithConstraints(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                // Dynamic carousel depth + playback state breathing spring
                                                val rawOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                                                val pageOffset = rawOffset.absoluteValue
                                                val pageScale = (1f - (pageOffset * 0.10f)).coerceIn(0.88f, 1f)
                                                val activeArtScale = if (page == pagerState.currentPage) playStateArtScale else 0.88f
                                                scaleX = pageScale * activeArtScale
                                                scaleY = pageScale * activeArtScale
                                                alpha = (1f - (pageOffset * 0.35f)).coerceIn(0.60f, 1f)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val squareSize = minOf(maxWidth, maxHeight) * 0.94f
                                        // Hardware-accelerated GPU ambient halo glow (zero recompositions during swipe)
                                        Box(
                                            modifier = Modifier
                                                .size(squareSize)
                                                .scale(1.22f)
                                                .graphicsLayer {
                                                    val rawOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                                                    val pageOffset = rawOffset.absoluteValue
                                                    val proximity = (1f - pageOffset * 2.5f).coerceIn(0f, 1f)
                                                    val h = if (isPlaying) haloState.value else 0.12f
                                                    alpha = proximity * h * (if (isPlaying) 0.85f else 0.20f)
                                                }
                                                .background(
                                                    brush = haloBrush,
                                                    shape = CircleShape
                                                )
                                        )

                                        val artShape = when (deckStyle) {
                                            PlayerDeckStyle.VINYL -> CircleShape
                                            PlayerDeckStyle.POSTER -> RoundedCornerShape(22.dp)
                                            PlayerDeckStyle.CARD -> RoundedCornerShape(22.dp)
                                        }
                                        val isCurrentPage = page == pagerState.currentPage
                                        Box(
                                            modifier = Modifier
                                                .then(
                                                    if (isCurrentPage) Modifier.sharedArtwork("artwork_${pageSong.id}")
                                                    else Modifier
                                                )
                                                .then(
                                                    if (deckStyle == PlayerDeckStyle.POSTER) {
                                                        Modifier.fillMaxWidth().fillMaxHeight(0.96f)
                                                    } else {
                                                        Modifier.size(squareSize)
                                                    }
                                                )
                                                .graphicsLayer {
                                                    if (isVinylMode && page == pagerState.currentPage) {
                                                        rotationZ = vinylRotation.value
                                                    }
                                                }
                                                .shadow(
                                                    elevation = if (page == pagerState.currentPage) artShadowElevation else 6.dp,
                                                    shape = artShape,
                                                    ambientColor = animatedVibrant.copy(alpha = 0.35f),
                                                    spotColor = Color.Black.copy(alpha = 0.45f)
                                                )
                                                .clip(artShape)
                                                .background(if (isVinylMode) Color(0xFF0D0D11) else DarkSurfaceVariant)
                                                .combinedClickable(
                                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                                    indication = null,
                                                    onClick = {},
                                                    onDoubleClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        deckStyle = when (deckStyle) {
                                                            PlayerDeckStyle.CARD -> PlayerDeckStyle.VINYL
                                                            PlayerDeckStyle.VINYL -> PlayerDeckStyle.POSTER
                                                            PlayerDeckStyle.POSTER -> PlayerDeckStyle.CARD
                                                        }
                                                    }
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isVinylMode) {
                                                // True grooved vinyl platter with centered 56% record label
                                                Box(
                                                    modifier = Modifier
                                                        .matchParentSize()
                                                        .background(
                                                            Brush.radialGradient(
                                                                colors = listOf(
                                                                    Color(0xFF1A1A20),
                                                                    Color(0xFF0A0A0D),
                                                                    Color(0xFF16161B),
                                                                    Color(0xFF08080A)
                                                                )
                                                            )
                                                        )
                                                        .border(1.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(squareSize * 0.78f)
                                                        .border(0.6.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(squareSize * 0.56f)
                                                        .clip(CircleShape)
                                                        .border(1.5.dp, animatedVibrant.copy(alpha = 0.45f), CircleShape),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    AsyncImage(
                                                        model = pageCoverRequest,
                                                        contentDescription = pageSong.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.matchParentSize()
                                                    )
                                                }
                                                // Sleek tiny metallic center spindle
                                                Box(
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFF141418))
                                                        .border(1.5.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                                                )
                                            } else {
                                                AudiophileVinylCover()

                                                AsyncImage(
                                                    model = pageCoverRequest,
                                                    contentDescription = pageSong.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.matchParentSize()
                                                )

                                                if (deckStyle == PlayerDeckStyle.POSTER) {
                                                    Box(
                                                        modifier = Modifier
                                                            .matchParentSize()
                                                            .background(
                                                                Brush.verticalGradient(
                                                                    colors = listOf(
                                                                        Color.Transparent,
                                                                        Color.Transparent,
                                                                        Color.Black.copy(alpha = 0.32f)
                                                                    )
                                                                )
                                                            )
                                                    )
                                                }
                                            }
                                        }

                                        // Animated Turntable Tonearm in VINYL mode
                                        if (isVinylMode && isCurrentPage) {
                                            val tonearmAngle by animateFloatAsState(
                                                targetValue = if (isPlaying) 4f else -22f,
                                                animationSpec = com.otium.audio.ui.theme.OtiumMotion.ArtworkSpring,
                                                label = "tonearm_angle"
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(top = 6.dp, end = 12.dp)
                                                    .graphicsLayer {
                                                        rotationZ = tonearmAngle
                                                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.1f)
                                                    },
                                                contentAlignment = Alignment.TopCenter
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFF26262E))
                                                        .border(1.2.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .padding(top = 12.dp)
                                                        .size(width = 3.5.dp, height = 74.dp)
                                                        .clip(RoundedCornerShape(2.dp))
                                                        .background(Color.White.copy(alpha = 0.72f))
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Track Title & Artist Information with Crossfade ─────────
                val activeDisplaySong = song
                val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl

                AnimatedContent(
                    targetState = activeDisplaySong,
                    transitionSpec = {
                        if (targetState.id != initialState.id) {
                            val dir = if (isRtl) -1 else 1
                            (slideInHorizontally(
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                initialOffsetX = { fullWidth -> dir * fullWidth / 5 }
                            ) + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                targetOffsetX = { fullWidth -> -dir * fullWidth / 5 }
                            ) + fadeOut(tween(160)))
                        } else {
                            fadeIn(tween(200)) togetherWith fadeOut(tween(160))
                        }
                    },
                    label = "track_title_crossfade"
                ) { targetSong ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = targetSong.displayTitle,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                textDirection = TextDirection.ContentOrLtr
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            modifier = Modifier.basicMarquee()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = buildString {
                                val cleanArtist = targetSong.artist.replace(Regex("[\\p{C}\\p{Z}]+"), " ").trim()
                                val cleanAlbum = targetSong.album.replace(Regex("[\\p{C}\\p{Z}]+"), " ").trim()

                                fun norm(s: String) = s.replace(Regex("[\\p{C}\\p{Z}|\\-_]+"), "").lowercase()
                                val isSame = norm(cleanArtist).isNotBlank() && norm(cleanArtist) == norm(cleanAlbum)

                                val unknownArtistLabel = stringResource(R.string.unknown_artist)
                                append(if (cleanArtist.isNotBlank()) cleanArtist else unknownArtistLabel)
                                if (cleanAlbum.isNotBlank() &&
                                    !cleanAlbum.equals("<unknown>", ignoreCase = true) &&
                                    !cleanAlbum.equals("unknown", ignoreCase = true) &&
                                    !isSame
                                ) {
                                    append("  •  ")
                                    append(cleanAlbum)
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(
                                textDirection = TextDirection.ContentOrLtr,
                                fontSize = 13.5.sp
                            ),
                            color = TextSecondary,
                            maxLines = 1,
                            modifier = Modifier.basicMarquee()
                        )

                        val rawSpecs = audioSpecs ?: ""
                        val displaySpecs = rawSpecs
                            .removePrefix("${targetSong.audioFormatBadge} • ")
                            .removePrefix("${targetSong.audioFormatBadge} · ")
                            .trim()
                        val isLosslessOrHiRes = remember(targetSong, audioSpecs) {
                            val badge = targetSong.audioFormatBadge.uppercase()
                            val spec = (audioSpecs ?: "").uppercase()
                            val isLossy = badge in listOf("MP3", "MPEG", "AAC", "OGG", "OPUS", "M4A") ||
                                spec.contains("MPEG") || spec.contains("MP3") || spec.contains("AAC") || spec.contains("VORBIS")
                            val isLosslessCodec = badge in listOf("FLAC", "WAV", "ALAC", "AIFF", "DSD") ||
                                spec.contains("FLAC") || spec.contains("WAV") || spec.contains("DSD") || spec.contains("ALAC")
                            val isHiResRate = spec.contains("96.0") || spec.contains("192.0") || spec.contains("88.2") ||
                                spec.contains("176.4") || spec.contains("384.0") || spec.contains("24-BIT") || spec.contains("32-BIT")

                            !isLossy && (isLosslessCodec || isHiResRate)
                        }
                        val isHqAudio = remember(targetSong, audioSpecs, isLosslessOrHiRes) {
                            if (isLosslessOrHiRes) false
                            else {
                                val spec = (audioSpecs ?: "").uppercase()
                                spec.contains("320") || (targetSong.durationMs > 0 && (targetSong.size * 8000L / targetSong.durationMs) >= 300_000L)
                            }
                        }

                        if (displaySpecs.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(DarkSurfaceContainer.copy(alpha = 0.90f))
                                    .border(0.5.dp, DarkCardBorder.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                    .clickable { showAudioInspector = true }
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Headphones,
                                    contentDescription = null,
                                    tint = AccentGold,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = displaySpecs,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.4.sp
                                    ),
                                    color = AccentGold.copy(alpha = 0.95f)
                                )
                                if (isLosslessOrHiRes) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(AccentGold.copy(alpha = 0.16f))
                                            .border(0.75.dp, DarkCardBorder, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = song.audioFormatBadge,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.6.sp
                                            ),
                                            color = AccentGold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // ── Track Precision Slider ──────────────────────────────────
                val waveformPeaks = waveformPeaksFlow?.collectAsState()?.value
                val useSquiggly by com.otium.audio.ui.theme.VisualStudiosPreferences
                    .isSquigglyScrubber(context)
                    .collectAsState()
                TrackSlider(
                    positionFlow = positionFlow,
                    durationMs = durationMs,
                    onSeekTo = onSeekTo,
                    onSeekBy = onSeekBy,
                    waveformSeed = song.id,
                    waveformPeaks = waveformPeaks,
                    isPlaying = isPlaying,
                    useSquiggly = useSquiggly,
                    activeColor = animatedVibrant,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                NowPlayingControls(
                    isPlaying = isPlaying,
                    repeatMode = repeatMode,
                    isShuffleEnabled = isShuffleEnabled,
                    activeAccent = animatedVibrant,
                    onPlayPause = onPlayPause,
                    onSkipNext = onSkipNext,
                    onSkipPrevious = onSkipPrevious,
                    onToggleRepeat = onToggleRepeat,
                    onToggleShuffle = onToggleShuffle,
                    haptic = haptic
                )

                Spacer(modifier = Modifier.height(8.dp))

                // ── One-Tap Quick Sound Profiles (Opentune-inspired DSP shortcuts) ──
                com.otium.audio.ui.components.nowplaying.QuickSoundProfilesRow(
                    playbackSpeed = playbackSpeed,
                    equalizerState = equalizerState,
                    activeAccent = animatedVibrant,
                    haptic = haptic,
                    onStudioFlat = {
                        onSetPlaybackSpeed(1.0f)
                        onEqualizerPresetSelected("Flat")
                        onBassBoostChange(0)
                        onReverbChange(0)
                    },
                    onWarmAnalog = {
                        onToggleEqualizer(true)
                        onSetPlaybackSpeed(1.0f)
                        onReverbChange(0)
                        onBassBoostChange(350)
                        onClarityChange(200)
                    },
                    onConcertHall = {
                        onToggleEqualizer(true)
                        onSetPlaybackSpeed(1.0f)
                        onReverbPresetChange("Hall")
                        onReverbChange(400)
                    },
                    onSlowedReverb = {
                        onToggleEqualizer(true)
                        onSetPlaybackSpeed(0.85f)
                        onReverbPresetChange("Hall")
                        onReverbChange(550)
                        onBassBoostChange(200)
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

                // ── Clean Quick Action Bar (Queue, Lyrics, EQ, Sleep Timer) ──
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showQueue = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = stringResource(R.string.cd_queue),
                            tint = TextSecondary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(onClick = { showLyrics = !showLyrics }) {
                        Icon(
                            imageVector = Icons.Default.Lyrics,
                            contentDescription = stringResource(R.string.cd_lyrics),
                            tint = if (showLyrics) AccentGold else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = { showEqualizer = true }) {
                        Icon(
                            imageVector = Icons.Default.Equalizer,
                            contentDescription = stringResource(R.string.cd_equalizer),
                            tint = if (equalizerState.isEnabled) AccentGold else TextSecondary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(onClick = { showSleepTimer = true }) {
                        Icon(
                            imageVector = Icons.Default.Bedtime,
                            contentDescription = stringResource(R.string.cd_sleep_timer),
                            tint = if (sleepTimerState.isActive) AccentGold else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }

            // ── More Actions Sheet ──────────────────────────────────────────
            if (showMoreSheet) {
                NowPlayingMoreSheet(
                    context = context,
                    showLyrics = showLyrics,
                    playbackSpeed = playbackSpeed,
                    sleepTimerState = sleepTimerState,
                    queueSize = queue.size,
                    onToggleLyrics = { showLyrics = !showLyrics },
                    onOpenSpeedDialog = { showSpeedDialog = true },
                    onOpenSleepTimer = { showSleepTimer = true },
                    onOpenQueue = { showQueue = true },
                    onEditTagClick = onEditTagClick,
                    onDismiss = { showMoreSheet = false }
                )
            }

            // ── Speed Dialog ────────────────────────────────────────────────
            if (showSpeedDialog) {
                NowPlayingSpeedDialog(
                    playbackSpeed = playbackSpeed,
                    onSetPlaybackSpeed = onSetPlaybackSpeed,
                    onDismiss = { showSpeedDialog = false }
                )
            }

            // ── Audio Inspector Dialog ─────────────────────────────────────
            if (showAudioInspector) {
                AudioInspectorDialog(
                    song = song,
                    audioSpecs = audioSpecs,
                    onDismiss = { showAudioInspector = false }
                )
            }

            // ── Equalizer Sheet ─────────────────────────────────────────────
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
                    onDismiss = { showEqualizer = false }
                )
            }

            // ── Queue Sheet ─────────────────────────────────────────────────
            if (showQueue) {
                QueueSheet(
                    queue = queue,
                    currentSong = song,
                    onPlayTrackAt = onPlayQueueIndex,
                    onRemoveTrackAt = onRemoveQueueItem,
                    onMoveTrack = onMoveQueueItem,
                    onClearQueue = onClearQueue,
                    onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
                    onDismiss = { showQueue = false }
                )
            }

            // ── Sleep Timer Dialog ──────────────────────────────────────────
            if (showSleepTimer) {
                SleepTimerDialog(
                    state = sleepTimerState,
                    onStartTimer = onStartSleepTimer,
                    onStartEndOfTrack = onStartSleepEndOfTrack,
                    onCancelTimer = onCancelSleepTimer,
                    onAddMinutes = onAddSleepMinutes,
                    onDismiss = { showSleepTimer = false }
                )
            }
        }
}
