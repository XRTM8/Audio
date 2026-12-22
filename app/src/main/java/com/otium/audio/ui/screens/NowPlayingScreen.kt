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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    var isDismissing by remember { mutableStateOf(false) }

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

    // Reset dismiss guard and drag offset whenever the sheet becomes visible again
    // (including when reopened mid-exit animation before leaving composition).
    val visState = com.otium.audio.ui.theme.LocalAnimatedVisibilityScope.current?.transition?.targetState
    LaunchedEffect(visState) {
        if (visState == null || visState == androidx.compose.animation.EnterExitState.Visible) {
            isDismissing = false
            dragY.snapTo(0f)
        }
    }

    LaunchedEffect(song.id) {
        if (!isDismissing) {
            runCatching { dragY.snapTo(0f) }
        }
        if (currentTrackIndex in playlist.indices && pagerState.currentPage != currentTrackIndex) {
            runCatching { pagerState.scrollToPage(currentTrackIndex) }
        }
    }

    fun triggerDismiss() {
        if (isDismissing) return
        isDismissing = true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onCollapse()
    }

    val verticalDraggableState = rememberDraggableState { delta ->
        if (isDismissing) return@rememberDraggableState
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
                enabled = !isDismissing,
                state = verticalDraggableState,
                orientation = Orientation.Vertical,
                onDragStopped = { velocity ->
                    if (isDismissing) return@draggable
                    if (dragY.value > dismissThreshold || velocity > 750f) {
                        // Do NOT snap dragY back to 0 during exit — that caused the
                        // sheet to visually jump back open before sliding shut.
                        triggerDismiss()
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
                NowPlayingArtworkDeck(
                    context = context,
                    song = song,
                    playlist = playlist,
                    pagerState = pagerState,
                    fastSnapFlingBehavior = fastSnapFlingBehavior,
                    showLyrics = showLyrics,
                    lyricsState = lyricsState,
                    positionFlow = positionFlow,
                    isPlaying = isPlaying,
                    deckStyle = deckStyle,
                    isVinylMode = isVinylMode,
                    vinylRotation = vinylRotation,
                    haloState = haloState,
                    haloBrush = haloBrush,
                    animatedVibrant = animatedVibrant,
                    playStateArtScale = playStateArtScale,
                    artShadowElevation = artShadowElevation,
                    haptic = haptic,
                    onSeekTo = onSeekTo,
                    onCycleDeckStyle = {
                        deckStyle = when (deckStyle) {
                            PlayerDeckStyle.CARD -> PlayerDeckStyle.VINYL
                            PlayerDeckStyle.VINYL -> PlayerDeckStyle.POSTER
                            PlayerDeckStyle.POSTER -> PlayerDeckStyle.CARD
                        }
                    },
                    modifier = Modifier.weight(1f)
                )

                // ── Track Title & Artist Information with Crossfade ─────────
                NowPlayingTrackInfo(
                    song = song,
                    audioSpecs = audioSpecs,
                    onOpenInspector = { showAudioInspector = true }
                )

                Spacer(modifier = Modifier.height(14.dp))

                // ── Track Precision Slider ──────────────────────────────────
                val waveformPeaks = waveformPeaksFlow?.collectAsStateWithLifecycle()?.value
                val useSquiggly by com.otium.audio.ui.theme.VisualStudiosPreferences
                    .isSquigglyScrubber(context)
                    .collectAsStateWithLifecycle()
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
                NowPlayingQuickActionBar(
                    showLyrics = showLyrics,
                    isEqualizerEnabled = equalizerState.isEnabled,
                    isSleepTimerActive = sleepTimerState.isActive,
                    onOpenQueue = { showQueue = true },
                    onToggleLyrics = { showLyrics = !showLyrics },
                    onOpenEqualizer = { showEqualizer = true },
                    onOpenSleepTimer = { showSleepTimer = true }
                )

                Spacer(modifier = Modifier.height(6.dp))
            }

            NowPlayingOverlaysHost(
                context = context,
                song = song,
                isPlaying = isPlaying,
                showLyrics = showLyrics,
                playbackSpeed = playbackSpeed,
                equalizerState = equalizerState,
                queue = queue,
                sleepTimerState = sleepTimerState,
                audioSpecs = audioSpecs,
                showMoreSheet = showMoreSheet,
                showSpeedDialog = showSpeedDialog,
                showAudioInspector = showAudioInspector,
                showEqualizer = showEqualizer,
                showQueue = showQueue,
                showSleepTimer = showSleepTimer,
                onDismissMore = { showMoreSheet = false },
                onToggleLyrics = { showLyrics = !showLyrics },
                onOpenSpeedDialog = { showSpeedDialog = true },
                onOpenSleepTimer = { showSleepTimer = true },
                onOpenQueue = { showQueue = true },
                onEditTagClick = onEditTagClick,
                onSetPlaybackSpeed = onSetPlaybackSpeed,
                onDismissSpeed = { showSpeedDialog = false },
                onDismissInspector = { showAudioInspector = false },
                onToggleEqualizer = onToggleEqualizer,
                onEqualizerBandChange = onEqualizerBandChange,
                onBassBoostChange = onBassBoostChange,
                onVirtualizerChange = onVirtualizerChange,
                onEqualizerPresetSelected = onEqualizerPresetSelected,
                onPreAmpChange = onPreAmpChange,
                onToggleAutoPreAmp = onToggleAutoPreAmp,
                onReverbChange = onReverbChange,
                onReverbPresetChange = onReverbPresetChange,
                onChorusChange = onChorusChange,
                onClarityChange = onClarityChange,
                onToggleCrossfeed = onToggleCrossfeed,
                onDismissEqualizer = { showEqualizer = false },
                onPlayQueueIndex = onPlayQueueIndex,
                onRemoveQueueItem = onRemoveQueueItem,
                onMoveQueueItem = onMoveQueueItem,
                onClearQueue = onClearQueue,
                onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
                onDismissQueue = { showQueue = false },
                onStartSleepTimer = onStartSleepTimer,
                onStartSleepEndOfTrack = onStartSleepEndOfTrack,
                onCancelSleepTimer = onCancelSleepTimer,
                onAddSleepMinutes = onAddSleepMinutes,
                onDismissSleepTimer = { showSleepTimer = false }
            )
        }
}
