package com.otium.audio.ui.theme

import android.provider.Settings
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
    private val _themePreset = kotlinx.coroutines.flow.MutableStateFlow<OtiumThemePreset?>(null)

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

    fun themePreset(context: android.content.Context): kotlinx.coroutines.flow.StateFlow<OtiumThemePreset> {
        if (_themePreset.value == null) {
            val saved = com.otium.audio.playback.PlaybackPersistence(context).getThemePreset()
            _themePreset.value = runCatching { OtiumThemePreset.valueOf(saved) }
                .getOrDefault(OtiumThemePreset.OLED_STUDIO)
        }
        @Suppress("UNCHECKED_CAST")
        return _themePreset as kotlinx.coroutines.flow.StateFlow<OtiumThemePreset>
    }

    fun setThemePreset(context: android.content.Context, preset: OtiumThemePreset) {
        com.otium.audio.playback.PlaybackPersistence(context).saveThemePreset(preset.name)
        _themePreset.value = preset
    }
}

/**
 * Applies smooth horizontal fading edges to scrollable rows so chips never clip harshly.
 */
fun Modifier.horizontalFadingEdge(edgeWidth: Dp = 20.dp): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fadePx = edgeWidth.toPx().coerceAtMost(size.width / 4f)
        if (fadePx > 0f && size.width > fadePx * 2f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to Color.Transparent,
                    (fadePx / size.width) to Color.Black,
                    1f - (fadePx / size.width) to Color.Black,
                    1f to Color.Transparent
                ),
                blendMode = BlendMode.DstIn
            )
        }
    }

@Composable
fun rememberReduceMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}
