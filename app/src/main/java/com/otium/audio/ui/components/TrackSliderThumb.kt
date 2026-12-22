package com.otium.audio.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otium.audio.ui.theme.LocalOtiumColors

/**
 * Tactile scrubber thumb shared between TrackSlider and MiniPlayerProgressBar.
 */
@Composable
fun PlayerScrubberThumb(
    isDragging: Boolean,
    currentSize: Dp,
    modifier: Modifier = Modifier
) {
    val shadowElevation by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 2.5.dp,
        animationSpec = tween(120),
        label = "thumb_shadow"
    )

    val coreSize by animateDpAsState(
        targetValue = if (isDragging) 4.5.dp else 2.5.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "thumb_core_size"
    )

    val haloAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.35f else 0.12f,
        animationSpec = tween(120),
        label = "thumb_halo_alpha"
    )

    val isDark = LocalOtiumColors.current.isDark
    val thumbBg = if (isDark) Color.White else Color(0xFF101217)
    val coreBg = if (isDark) Color(0xFF14141A) else Color.White
    val rimColor = if (isDark) Color(0x28000000) else Color(0x28FFFFFF)

    Box(
        modifier = modifier
            .size(currentSize)
            .shadow(
                elevation = shadowElevation,
                shape = CircleShape,
                spotColor = Color(0x99000000),
                ambientColor = Color(0x40000000)
            )
            .clip(CircleShape)
            .background(thumbBg)
            .border(1.dp, rimColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(0.75.dp, thumbBg.copy(alpha = haloAlpha), CircleShape)
        )

        Box(
            modifier = Modifier
                .size(coreSize)
                .clip(CircleShape)
                .background(coreBg)
        )
    }
}

internal fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val minStr = if (minutes < 10) "0$minutes" else minutes.toString()
    val secStr = if (seconds < 10) "0$seconds" else seconds.toString()
    return "$minStr:$secStr"
}
