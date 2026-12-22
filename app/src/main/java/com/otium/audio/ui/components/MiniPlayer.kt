package com.otium.audio.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import com.otium.audio.ui.theme.OtiumMotion
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import androidx.compose.ui.res.stringResource
import com.otium.audio.R
import com.otium.audio.data.model.Song
import com.otium.audio.ui.theme.DarkCardBorder
import com.otium.audio.ui.theme.DarkSurface
import com.otium.audio.ui.theme.DarkSurfaceContainer
import com.otium.audio.ui.theme.DarkSurfaceElevated
import com.otium.audio.ui.theme.DarkSurfaceVariant
import com.otium.audio.ui.theme.LocalOtiumColors
import com.otium.audio.ui.theme.TextPrimary
import com.otium.audio.ui.theme.TextSecondary
import com.otium.audio.ui.theme.TextTertiary
import com.otium.audio.ui.theme.rememberTrackColors
import com.otium.audio.ui.theme.sharedArtwork
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.roundToInt


/**
 * Poweramp-grade Full-Width Flat Bottom Console Player.
 * Large comfortable touch target seek strip with tactile thumb, enlarged artwork, expanded typography,
 * full playback controls (SkipPrevious, Play/Pause, SkipNext) and zero-allocation scrubber.
 */
@Composable
fun MiniPlayer(
    currentSong: Song,
    isPlaying: Boolean,
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    onPlayPauseClick: () -> Unit,
    onSkipNextClick: () -> Unit,
    onPlayerClick: () -> Unit,
    onSkipPreviousClick: () -> Unit = {},
    onSeekTo: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val hasAlbumArt = currentSong.albumArtUri != android.net.Uri.EMPTY
    val thumbReq = if (hasAlbumArt) {
        remember(currentSong.albumArtUri) {
            ImageRequest.Builder(context)
                .data(currentSong.albumArtUri)
                .size(160, 160)
                .bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        }
    } else null

    val playInteraction = remember { MutableInteractionSource() }
    val isPlayPressed by playInteraction.collectIsPressedAsState()
    val btnScale by animateFloatAsState(
        targetValue = if (isPlayPressed) 0.86f else (if (isPlaying) 1.0f else 0.94f),
        animationSpec = OtiumMotion.ButtonSpring,
        label = "mini_btn_scale"
    )

    val artScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.93f,
        animationSpec = OtiumMotion.ButtonSpring,
        label = "mini_art_scale"
    )

    val prevInteraction = remember { MutableInteractionSource() }
    val isPrevPressed by prevInteraction.collectIsPressedAsState()
    val prevScale by animateFloatAsState(
        targetValue = if (isPrevPressed) 0.82f else 1.0f,
        animationSpec = OtiumMotion.ButtonSpring,
        label = "mini_prev_scale"
    )

    val nextInteraction = remember { MutableInteractionSource() }
    val isNextPressed by nextInteraction.collectIsPressedAsState()
    val nextScale by animateFloatAsState(
        targetValue = if (isNextPressed) 0.82f else 1.0f,
        animationSpec = OtiumMotion.ButtonSpring,
        label = "mini_next_scale"
    )

    val isDark = LocalOtiumColors.current.isDark
    val trackColors = rememberTrackColors(context, currentSong.albumArtUri)
    val animatedVibrant by animateColorAsState(
        targetValue = trackColors.vibrant,
        animationSpec = tween(500),
        label = "mini_vibrant"
    )
    val animatedDarkVibrant by animateColorAsState(
        targetValue = trackColors.darkVibrant,
        animationSpec = tween(500),
        label = "mini_dark_vibrant"
    )

    val baseBg = LocalOtiumColors.current.sheetBackground
    val miniPlayerBg = remember(baseBg, animatedDarkVibrant, animatedVibrant, isDark) {
        if (isDark) {
            lerp(baseBg, animatedDarkVibrant, 0.28f)
        } else {
            lerp(baseBg, animatedVibrant, 0.08f)
        }
    }
    val dynamicBorder = if (isDark) {
        lerp(DarkCardBorder, animatedVibrant, 0.24f)
    } else {
        lerp(DarkCardBorder, animatedVibrant, 0.30f)
    }
    val dynamicProgressColor = if (isDark) {
        lerp(Color.White, animatedVibrant, 0.45f)
    } else {
        lerp(Color(0xFF101217), animatedVibrant, 0.55f)
    }

    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 44.dp.toPx() }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val animatedSwipeX by animateFloatAsState(
        targetValue = (dragOffsetX * 0.35f).coerceIn(-36f, 36f),
        animationSpec = OtiumMotion.SnappySpring,
        label = "mini_swipe_x"
    )

    androidx.compose.material3.Surface(
        color = miniPlayerBg.copy(alpha = 0.96f),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(0.75.dp, dynamicBorder),
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .graphicsLayer {
                translationX = animatedSwipeX
            }
            .clip(RoundedCornerShape(16.dp))
            .pointerInput(currentSong.id) {
                detectDragGestures(
                    onDragStart = {
                        dragOffsetX = 0f
                        dragOffsetY = 0f
                    },
                    onDragEnd = {
                        if (abs(dragOffsetY) > abs(dragOffsetX) && dragOffsetY < -swipeThresholdPx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPlayerClick()
                        } else if (abs(dragOffsetX) > swipeThresholdPx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (dragOffsetX < 0) onSkipNextClick() else onSkipPreviousClick()
                        }
                        dragOffsetX = 0f
                        dragOffsetY = 0f
                    },
                    onDragCancel = {
                        dragOffsetX = 0f
                        dragOffsetY = 0f
                    }
                ) { change, dragAmount ->
                    dragOffsetX += dragAmount.x
                    dragOffsetY += dragAmount.y
                    change.consume()
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onPlayerClick() }
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(start = 10.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
            // Track Info Clickable Zone (Artwork + Title + Artist) - Opens large window instantly with zero latency
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPlayerClick()
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Album Art with subtle playback breathe + Shared Element Transition
                Box(
                    modifier = Modifier
                        .sharedArtwork("artwork_${currentSong.id}")
                        .graphicsLayer {
                            scaleX = artScale
                            scaleY = artScale
                        }
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DarkSurfaceVariant)
                        .border(0.6.dp, DarkCardBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = TextTertiary,
                        modifier = Modifier.size(24.dp)
                    )

                    if (thumbReq != null) {
                        AsyncImage(
                            model = thumbReq,
                            contentDescription = currentSong.displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Title & Artist - Direct tap to expand large window
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = currentSong.displayTitle,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            textDirection = TextDirection.ContentOrLtr
                        ),
                        color = TextPrimary,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = currentSong.artist,
                        style = MaterialTheme.typography.bodySmall.copy(
                            textDirection = TextDirection.ContentOrLtr,
                            fontSize = 11.5.sp
                        ),
                        color = TextSecondary,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Playback controls cluster in fixed LTR order - High-reliability tactile buttons
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Skip Previous Button
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .graphicsLayer {
                                scaleX = prevScale
                                scaleY = prevScale
                            }
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = prevInteraction,
                                indication = null,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSkipPreviousClick()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Tactile Play/Pause Circle
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .graphicsLayer {
                                scaleX = btnScale
                                scaleY = btnScale
                            }
                            .shadow(
                                elevation = if (isPlayPressed) 2.dp else 5.dp,
                                shape = CircleShape,
                                spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                            )
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(
                                interactionSource = playInteraction,
                                indication = null,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onPlayPauseClick()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = isPlaying,
                            transitionSpec = {
                                (scaleIn(OtiumMotion.ButtonSpring) + fadeIn(tween(140))) togetherWith
                                (scaleOut(tween(90)) + fadeOut(tween(90)))
                            },
                            label = "mini_play_icon"
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }

                    // Skip Next Button
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .graphicsLayer {
                                scaleX = nextScale
                                scaleY = nextScale
                            }
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = nextInteraction,
                                indication = null,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSkipNextClick()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = stringResource(R.string.cd_next),
                            tint = TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            }

            // Sleek bottom hairline progress bar inside the floating pill
            MiniPlayerProgressBar(
                positionFlow = positionFlow,
                durationMs = durationMs,
                activeColor = dynamicProgressColor,
                onSeekTo = onSeekTo
            )
        }
    }
}

/**
 * Studio Precision Progress Bar lives in [MiniPlayerProgressBar.kt].
 */
