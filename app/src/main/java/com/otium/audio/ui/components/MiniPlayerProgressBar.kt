package com.otium.audio.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.otium.audio.ui.theme.LocalOtiumColors
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/**
 * Interactive seekbar embedded in the floating MiniPlayer.
 */
@Composable
internal fun MiniPlayerProgressBar(
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    activeColor: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val position by positionFlow.collectAsStateWithLifecycle()
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    val safeDuration = if (durationMs > 0) durationMs.toFloat() else 1f
    val currentFraction = if (isDragging) {
        dragProgress
    } else if (durationMs > 0) {
        (position.toFloat() / safeDuration).coerceIn(0f, 1f)
    } else {
        0f
    }

    val restingBarHeight = 2.5.dp
    val draggingBarHeight = 5.dp
    val barHeight by animateDpAsState(
        targetValue = if (isDragging) draggingBarHeight else restingBarHeight,
        animationSpec = tween(120),
        label = "mini_bar_height"
    )

    val restingThumbSize = 8.dp
    val draggingThumbSize = 15.dp
    val currentThumbSize by animateDpAsState(
        targetValue = if (isDragging) draggingThumbSize else restingThumbSize,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "mini_thumb_size"
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .height(14.dp)
                .pointerInput(safeDuration) {
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val width = size.width.toFloat()
                            if (width <= 0f) continue

                            val thumbBaseRadius = restingThumbSize.toPx() / 2f
                            val usable = (width - 2 * thumbBaseRadius).coerceAtLeast(1f)

                            isDragging = true
                            dragProgress = ((down.position.x - thumbBaseRadius) / usable).coerceIn(0f, 1f)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        val targetPosition = if (durationMs > 0) {
                                            (dragProgress * durationMs.toFloat()).toLong().coerceIn(0L, durationMs)
                                        } else 0L
                                        onSeekTo(targetPosition)
                                        change.consume()
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        break
                                    }
                                    dragProgress = ((change.position.x - thumbBaseRadius) / usable).coerceAtLeast(0f)
                                        .coerceAtMost(1f)
                                    change.consume()
                                }
                            } finally {
                                isDragging = false
                            }
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            val density = LocalDensity.current
            val totalWidthPx = constraints.maxWidth.toFloat()
            val thumbBaseRadiusPx = with(density) { restingThumbSize.toPx() / 2f }
            val usableWidth = (totalWidthPx - 2 * thumbBaseRadiusPx).coerceAtLeast(1f)
            val thumbCenterPx = thumbBaseRadiusPx + currentFraction * usableWidth
            val currentThumbSizePx = with(density) { currentThumbSize.toPx() }

            val isDark = LocalOtiumColors.current.isDark

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(barHeight / 2f))
                    .background(if (isDark) Color(0x22FFFFFF) else Color(0xFFDDE1E8))
            )

            val activeEndPx = if (currentFraction >= 0.999f) totalWidthPx else thumbCenterPx
            val activeTrackWidth = with(density) { activeEndPx.toDp() }
            if (currentFraction > 0.0001f) {
                Box(
                    modifier = Modifier
                        .width(activeTrackWidth)
                        .height(barHeight)
                        .align(Alignment.CenterStart)
                        .clip(RoundedCornerShape(barHeight / 2f))
                        .background(activeColor)
                )
            }

            if (isDragging) {
                val thumbLeftOffsetPx = (thumbCenterPx - currentThumbSizePx / 2f)
                    .roundToInt()
                    .coerceIn(0, (totalWidthPx - currentThumbSizePx).roundToInt().coerceAtLeast(0))

                Box(
                    modifier = Modifier
                        .offset { IntOffset(x = thumbLeftOffsetPx, y = 0) }
                        .align(Alignment.CenterStart)
                ) {
                    PlayerScrubberThumb(
                        isDragging = true,
                        currentSize = currentThumbSize
                    )
                }
            }
        }
    }
}
