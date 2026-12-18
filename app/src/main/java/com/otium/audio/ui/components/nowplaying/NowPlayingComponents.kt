package com.otium.audio.ui.components.nowplaying

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import com.otium.audio.R
import com.otium.audio.playback.EqualizerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.otium.audio.ui.theme.AccentGold
import com.otium.audio.ui.theme.DarkCardBorder
import com.otium.audio.ui.theme.DarkSurfaceContainer
import com.otium.audio.ui.theme.ErrorRed
import com.otium.audio.ui.theme.LocalOtiumColors
import com.otium.audio.ui.theme.OtiumMotion
import com.otium.audio.ui.theme.TextPrimary
import com.otium.audio.ui.theme.TextSecondary
import com.otium.audio.ui.theme.horizontalFadingEdge

@Composable
fun NowPlayingTopBar(
    audioFormatBadge: String,
    isFavorite: Boolean,
    isEqualizerEnabled: Boolean,
    onCollapse: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenMore: () -> Unit,
    onCycleDeckStyle: (() -> Unit)? = null,
    haptic: HapticFeedback,
    modifier: Modifier = Modifier
) {
    val favScale by animateFloatAsState(
        targetValue = if (isFavorite) 1.15f else 1.0f,
        animationSpec = OtiumMotion.ButtonSpring,
        label = "fav_pop"
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            IconButton(
                onClick = onCollapse,
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Collapse",
                    tint = TextPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }

            val isDark = LocalOtiumColors.current.isDark
            // Truly Centered Lossless / Format Badge Pill
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isDark) DarkSurfaceContainer.copy(alpha = 0.9f) else Color(0xFFEFF2F7))
                    .border(0.6.dp, DarkCardBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = audioFormatBadge,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = TextPrimary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                if (onCycleDeckStyle != null) {
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCycleDeckStyle()
                    }) {
                        Icon(
                            imageVector = Icons.Default.Album,
                            contentDescription = "Switch Player Style",
                            tint = TextSecondary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                val burstScale = remember { Animatable(0.6f) }
                val burstAlpha = remember { Animatable(0f) }
                var previousFav by remember { mutableStateOf(isFavorite) }
                LaunchedEffect(isFavorite) {
                    if (isFavorite && !previousFav) {
                        burstScale.snapTo(0.7f)
                        burstAlpha.snapTo(0.75f)
                        burstScale.animateTo(1.85f, tween(340))
                        burstAlpha.animateTo(0f, tween(200))
                    }
                    previousFav = isFavorite
                }

                Box(contentAlignment = Alignment.Center) {
                    if (burstAlpha.value > 0.01f) {
                        Canvas(modifier = Modifier.size(30.dp)) {
                            drawCircle(
                                color = ErrorRed.copy(alpha = burstAlpha.value),
                                radius = (size.minDimension / 2f) * burstScale.value,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                            )
                        }
                    }
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggleFavorite()
                    }) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite) ErrorRed else TextSecondary,
                            modifier = Modifier
                                .graphicsLayer {
                                    scaleX = favScale
                                    scaleY = favScale
                                }
                                .size(22.dp)
                        )
                    }
                }

                IconButton(onClick = onOpenMore) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More",
                        tint = TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun NowPlayingControls(
    isPlaying: Boolean,
    repeatMode: Int,
    isShuffleEnabled: Boolean,
    activeAccent: Color,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    haptic: HapticFeedback,
    modifier: Modifier = Modifier
) {
    val isDark = LocalOtiumColors.current.isDark
    val effectiveAccent = if (!isDark && activeAccent.luminance() > 0.75f) Color(0xFF101217) else activeAccent

    // Play/Pause tactile press physics
    val playInteraction = remember { MutableInteractionSource() }
    val isPlayPressed by playInteraction.collectIsPressedAsState()
    val playBtnScale by animateFloatAsState(
        targetValue = if (isPlayPressed) 0.88f else (if (isPlaying) 1.0f else 0.94f),
        animationSpec = OtiumMotion.ButtonSpring,
        label = "play_scale"
    )
    val playElevation by animateDpAsState(
        targetValue = if (isPlayPressed) 4.dp else (if (isPlaying) 18.dp else 8.dp),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "play_elevation"
    )

    // Previous & Next tactile springs
    val prevInteraction = remember { MutableInteractionSource() }
    val isPrevPressed by prevInteraction.collectIsPressedAsState()
    val prevScale by animateFloatAsState(
        targetValue = if (isPrevPressed) 0.82f else 1.0f,
        animationSpec = OtiumMotion.ButtonSpring,
        label = "prev_scale"
    )

    val nextInteraction = remember { MutableInteractionSource() }
    val isNextPressed by nextInteraction.collectIsPressedAsState()
    val nextScale by animateFloatAsState(
        targetValue = if (isNextPressed) 0.82f else 1.0f,
        animationSpec = OtiumMotion.ButtonSpring,
        label = "next_scale"
    )

    // Repeat & Shuffle tactile springs
    val repeatInteraction = remember { MutableInteractionSource() }
    val isRepeatPressed by repeatInteraction.collectIsPressedAsState()
    val repeatScale by animateFloatAsState(
        targetValue = if (isRepeatPressed) 0.82f else (if (repeatMode != Player.REPEAT_MODE_OFF) 1.08f else 1.0f),
        animationSpec = OtiumMotion.ButtonSpring,
        label = "repeat_scale"
    )

    val shuffleInteraction = remember { MutableInteractionSource() }
    val isShufflePressed by shuffleInteraction.collectIsPressedAsState()
    val shuffleScale by animateFloatAsState(
        targetValue = if (isShufflePressed) 0.82f else (if (isShuffleEnabled) 1.08f else 1.0f),
        animationSpec = OtiumMotion.ButtonSpring,
        label = "shuffle_scale"
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Repeat Button
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .graphicsLayer {
                        scaleX = repeatScale
                        scaleY = repeatScale
                    }
                    .clickable(
                        interactionSource = repeatInteraction,
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleRepeat()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (repeatMode) {
                        Player.REPEAT_MODE_ONE -> Icons.Default.RepeatOne
                        Player.REPEAT_MODE_ALL -> Icons.Default.Repeat
                        else -> Icons.Default.Repeat
                    },
                    contentDescription = "Repeat",
                    tint = if (repeatMode != Player.REPEAT_MODE_OFF) effectiveAccent else TextSecondary.copy(alpha = 0.5f),
                    modifier = Modifier.size(23.dp)
                )
            }

            // Skip Previous Button
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .graphicsLayer {
                        scaleX = prevScale
                        scaleY = prevScale
                    }
                    .clickable(
                        interactionSource = prevInteraction,
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipPrevious()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.SkipPrevious,
                    contentDescription = "Previous",
                    tint = TextPrimary,
                    modifier = Modifier.size(34.dp)
                )
            }

            // Play/Pause tactile circular capsule with dynamic depth and icon morph
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = playBtnScale
                        scaleY = playBtnScale
                    }
                    .size(68.dp)
                    .shadow(
                        elevation = playElevation,
                        shape = CircleShape,
                        spotColor = if (isDark) effectiveAccent.copy(alpha = 0.55f) else Color(0x33000000)
                    )
                    .clip(CircleShape)
                    .background(effectiveAccent)
                    .clickable(
                        interactionSource = playInteraction,
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPlayPause()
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
                    label = "play_pause_icon_morph"
                ) { playing ->
                    Icon(
                        imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = if (effectiveAccent.luminance() > 0.5f) Color.Black else Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            // Skip Next Button
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .graphicsLayer {
                        scaleX = nextScale
                        scaleY = nextScale
                    }
                    .clickable(
                        interactionSource = nextInteraction,
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipNext()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "Next",
                    tint = TextPrimary,
                    modifier = Modifier.size(34.dp)
                )
            }

            // Shuffle Button
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .graphicsLayer {
                        scaleX = shuffleScale
                        scaleY = shuffleScale
                    }
                    .clickable(
                        interactionSource = shuffleInteraction,
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleShuffle()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (isShuffleEnabled) effectiveAccent else TextSecondary.copy(alpha = 0.5f),
                    modifier = Modifier.size(23.dp)
                )
            }
        }
    }
}

@Composable
fun QuickSoundProfilesRow(
    playbackSpeed: Float,
    equalizerState: EqualizerState,
    activeAccent: Color,
    haptic: HapticFeedback,
    onStudioFlat: () -> Unit,
    onWarmAnalog: () -> Unit,
    onConcertHall: () -> Unit,
    onSlowedReverb: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSlowedReverbActive = playbackSpeed < 0.9f && equalizerState.reverbStrength > 0
    val isWarmActive = equalizerState.isEnabled && equalizerState.bassBoostStrength >= 300 && !isSlowedReverbActive
    val isHallActive = equalizerState.isEnabled && equalizerState.reverbStrength > 0 && playbackSpeed >= 0.95f
    val isStudioFlatActive = !isSlowedReverbActive && !isWarmActive && !isHallActive

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = activeAccent.copy(alpha = 0.22f),
        selectedLabelColor = TextPrimary,
        containerColor = DarkSurfaceContainer.copy(alpha = 0.72f),
        labelColor = TextSecondary
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalFadingEdge(22.dp)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = isStudioFlatActive,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onStudioFlat()
            },
            label = { Text(stringResource(R.string.profile_studio_flat), fontSize = 11.sp, fontWeight = FontWeight.Medium) },
            colors = chipColors
        )
        FilterChip(
            selected = isWarmActive,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onWarmAnalog()
            },
            label = { Text(stringResource(R.string.profile_warm_analog), fontSize = 11.sp, fontWeight = FontWeight.Medium) },
            colors = chipColors
        )
        FilterChip(
            selected = isHallActive,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onConcertHall()
            },
            label = { Text(stringResource(R.string.profile_concert_hall), fontSize = 11.sp, fontWeight = FontWeight.Medium) },
            colors = chipColors
        )
        FilterChip(
            selected = isSlowedReverbActive,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSlowedReverb()
            },
            label = { Text(stringResource(R.string.profile_slowed_reverb), fontSize = 11.sp, fontWeight = FontWeight.Medium) },
            colors = chipColors
        )
    }
}
