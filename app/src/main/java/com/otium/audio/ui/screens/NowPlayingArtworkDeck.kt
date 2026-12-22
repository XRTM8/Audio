package com.otium.audio.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.otium.audio.data.lyrics.LyricCardExporter
import com.otium.audio.data.lyrics.LyricsLoadState
import com.otium.audio.data.lyrics.TrackLyrics
import com.otium.audio.data.model.Song
import com.otium.audio.ui.components.LyricsSheet
import com.otium.audio.ui.components.nowplaying.AudiophileVinylCover
import com.otium.audio.ui.theme.DarkSurfaceVariant
import com.otium.audio.ui.theme.OtiumMotion
import com.otium.audio.ui.theme.sharedArtwork
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.absoluteValue

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NowPlayingArtworkDeck(
    context: Context,
    song: Song,
    playlist: List<Song>,
    pagerState: PagerState,
    fastSnapFlingBehavior: TargetedFlingBehavior,
    showLyrics: Boolean,
    lyricsState: LyricsLoadState,
    positionFlow: StateFlow<Long>,
    isPlaying: Boolean,
    deckStyle: PlayerDeckStyle,
    isVinylMode: Boolean,
    vinylRotation: Animatable<Float, AnimationVector1D>,
    haloState: State<Float>,
    haloBrush: Brush,
    animatedVibrant: Color,
    playStateArtScale: Float,
    artShadowElevation: Dp,
    haptic: HapticFeedback,
    onSeekTo: (Long) -> Unit,
    onCycleDeckStyle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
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
                            LyricCardExporter.shareLyricCard(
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
                                    .background(brush = haloBrush, shape = CircleShape)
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
                                        if (isVinylMode && isCurrentPage) {
                                            rotationZ = vinylRotation.value
                                        }
                                    }
                                    .shadow(
                                        elevation = if (isCurrentPage) artShadowElevation else 6.dp,
                                        shape = artShape,
                                        ambientColor = animatedVibrant.copy(alpha = 0.35f),
                                        spotColor = Color.Black.copy(alpha = 0.45f)
                                    )
                                    .clip(artShape)
                                    .background(if (isVinylMode) Color(0xFF0D0D11) else DarkSurfaceVariant)
                                    .combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {},
                                        onDoubleClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onCycleDeckStyle()
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isVinylMode) {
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

                            if (isVinylMode && isCurrentPage) {
                                val tonearmAngle by animateFloatAsState(
                                    targetValue = if (isPlaying) 4f else -22f,
                                    animationSpec = OtiumMotion.ArtworkSpring,
                                    label = "tonearm_angle"
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 6.dp, end = 12.dp)
                                        .graphicsLayer {
                                            rotationZ = tonearmAngle
                                            transformOrigin = TransformOrigin(0.5f, 0.1f)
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
}
