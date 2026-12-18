package com.otium.audio.ui.theme

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Universal tactile spring motion specifications.
 * Calibrated for physical feel with zero artificial lag or frame drops.
 */
object OtiumMotion {
    /**
     * Iconic fluid spring for artwork expansion and relaxation (Apple Music style).
     */
    val ArtworkSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessLow
    )

    /**
     * Tactile hardware button compression and rebound spring (Nothing OS / Braun style).
     */
    val ButtonSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )

    val ButtonSpringDp = spring<androidx.compose.ui.unit.Dp>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )

    /**
     * Snappy micro-interaction spring for pills and chips.
     */
    val SnappySpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
}

/**
 * High-performance tactile press modifier.
 * Gently cushions the element under the user's touch and rebounds with a subtle spring bounce.
 */
@Composable
fun Modifier.tactilePress(
    pressedScale: Float = 0.92f,
    hapticType: HapticFeedbackType? = HapticFeedbackType.TextHandleMove,
    onClick: (() -> Unit)? = null
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1.0f,
        animationSpec = OtiumMotion.ButtonSpring,
        label = "tactile_scale"
    )
    val haptic = LocalHapticFeedback.current

    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {
                        if (hapticType != null) {
                            haptic.performHapticFeedback(hapticType)
                        }
                        onClick()
                    }
                )
            } else {
                Modifier
            }
        )
}

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

val LocalAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Attaches a Compose Shared Element transition to album artwork when both
 * SharedTransitionScope and AnimatedVisibilityScope are provided.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedArtwork(key: Any): Modifier {
    val sharedScope = LocalSharedTransitionScope.current
    val animScope = LocalAnimatedVisibilityScope.current
    return if (sharedScope != null && animScope != null) {
        with(sharedScope) {
            this@sharedArtwork.sharedElement(
                state = rememberSharedContentState(key = key),
                animatedVisibilityScope = animScope
            )
        }
    } else {
        this
    }
}

/**
 * Reactive Visual Studios preferences so toggles in SettingsSheet reflect live
 * in NowPlayingScreen without needing extra parameters down the UI tree.
 */
object VisualStudiosPreferences {
    private val _squigglyScrubber = kotlinx.coroutines.flow.MutableStateFlow<Boolean?>(null)
    private val _adaptiveTheme = kotlinx.coroutines.flow.MutableStateFlow<Boolean?>(null)

    fun isSquigglyScrubber(context: android.content.Context): kotlinx.coroutines.flow.StateFlow<Boolean> {
        if (_squigglyScrubber.value == null) {
            _squigglyScrubber.value = com.otium.audio.playback.PlaybackPersistence(context).isSquigglyScrubberEnabled()
        }
        @Suppress("UNCHECKED_CAST")
        return _squigglyScrubber as kotlinx.coroutines.flow.StateFlow<Boolean>
    }

    fun setSquigglyScrubber(context: android.content.Context, enabled: Boolean) {
        com.otium.audio.playback.PlaybackPersistence(context).saveSquigglyScrubber(enabled)
        _squigglyScrubber.value = enabled
    }

    fun isAdaptiveTheme(context: android.content.Context): kotlinx.coroutines.flow.StateFlow<Boolean> {
        if (_adaptiveTheme.value == null) {
            _adaptiveTheme.value = com.otium.audio.playback.PlaybackPersistence(context).isAdaptiveThemeEnabled()
        }
        @Suppress("UNCHECKED_CAST")
        return _adaptiveTheme as kotlinx.coroutines.flow.StateFlow<Boolean>
    }

    fun setAdaptiveTheme(context: android.content.Context, enabled: Boolean) {
        com.otium.audio.playback.PlaybackPersistence(context).saveAdaptiveTheme(enabled)
        _adaptiveTheme.value = enabled
    }
}
