package com.otium.audio.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import com.otium.audio.ui.theme.OtiumMotion
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.otium.audio.R
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otium.audio.ui.theme.LocalOtiumColors
import com.otium.audio.ui.theme.DarkCardBorder
import com.otium.audio.ui.theme.DarkSurfaceVariant
import com.otium.audio.ui.theme.TextPrimary
import com.otium.audio.ui.theme.TextSecondary
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/**
 * Tactile Studio Scrubber Thumb ("العتلة الاحترافية").
 * عتلة نقية ومصقولة بتصميم تيتانيوم فاخر (Titanium White & Obsidian Glass):
 * - قرص أبيض تيتانيوم نقي مع حافة خارجية دقيقة مضادة للتداخل
 * - ظل محيطي وبؤري دقيق يمنح العتلة عمقاً طبيعياً فاخراً
 * - نواة معدنية داكنة دقيقة (Center Detent Core) مستوحاة من أجهزة الاستوديو الاحترافية
 * - استجابة حركية ونبضية فورية أثناء اللمس والسحب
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
        // Specular outer ring highlight
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(0.75.dp, thumbBg.copy(alpha = haloAlpha), CircleShape)
        )

        // Precision studio core dot (Tactile hardware detent indicator)
        Box(
            modifier = Modifier
                .size(coreSize)
                .clip(CircleShape)
                .background(coreBg)
        )
    }
}

/**
 * Precision Studio Seekbar (شريط التقدم الاحترافي داخل المشغل الرئيسي).
 * - شريط مكبر وأنيق بسمك 6.5dp في الوضع العادي، ويتوسع بنعومة إلى 9dp أثناء اللمس والتمرير.
 * - عتلة احترافية مصقولة ("العتلة نفسها") بقطر 14.5dp تتوسع بنوابض مرنة إلى 20dp أثناء السحب.
 * - إمكانية التحكم الكاملة: نقر فوري للتقديم/التأخير، وسحب سلس جداً بدون أي تأخير على 120 فريم.
 * - أزرار القفز السريع [-10 ث] و [+10 ث] مع استجابة لمسية.
 */
@Composable
fun TrackSlider(
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onSeekBy: ((Long) -> Unit)? = null,
    waveformSeed: Long = 0L,
    waveformPeaks: FloatArray? = null,
    isPlaying: Boolean = true,
    useSquiggly: Boolean = false,
    activeColor: Color? = null
) {
    val haptic = LocalHapticFeedback.current
    val position by positionFlow.collectAsState()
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

    val displayedPosition = if (isDragging) {
        (dragProgress * safeDuration).toLong()
    } else {
        position
    }

    val restingWaveformHeight = 18.dp
    val draggingWaveformHeight = 28.dp
    val waveformHeight by animateDpAsState(
        targetValue = if (isDragging) draggingWaveformHeight else restingWaveformHeight,
        animationSpec = tween(120),
        label = "waveform_height"
    )

    val restingThumbSize = 14.5.dp
    val draggingThumbSize = 20.dp
    val currentThumbSize by animateDpAsState(
        targetValue = if (isDragging) draggingThumbSize else restingThumbSize,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "slider_thumb_size"
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = modifier.fillMaxWidth()) {
            // Touch interaction zone (48dp comfortable target)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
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
                                var lastHapticProgress = dragProgress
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
                                        val newProgress = ((change.position.x - thumbBaseRadius) / usable).coerceIn(0f, 1f)
                                        if (kotlin.math.abs(newProgress - lastHapticProgress) >= 0.035f) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            lastHapticProgress = newProgress
                                        }
                                        dragProgress = newProgress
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

                // Waveform calculation
                val barWidthDp = 2.8.dp
                val barGapDp = 1.6.dp
                val barWidthPx = with(density) { barWidthDp.toPx() }
                val barGapPx = with(density) { barGapDp.toPx() }
                val barSlotPx = barWidthPx + barGapPx
                val barCount = remember(totalWidthPx, barSlotPx) {
                    (totalWidthPx / barSlotPx).toInt().coerceAtLeast(16)
                }

                val peaks = remember(waveformPeaks, barCount, waveformSeed) {
                    if (waveformPeaks != null && waveformPeaks.isNotEmpty()) {
                        FloatArray(barCount) { i ->
                            val idx = (i.toFloat() / barCount * waveformPeaks.size).toInt().coerceIn(0, waveformPeaks.size - 1)
                            waveformPeaks[idx].coerceIn(0.18f, 1f)
                        }
                    } else {
                        val random = java.util.Random(waveformSeed xor 0x5DEECE66DL)
                        val f1 = 0.09f + (random.nextFloat() * 0.05f)
                        val f2 = 0.23f + (random.nextFloat() * 0.08f)
                        val f3 = 0.51f + (random.nextFloat() * 0.15f)
                        val offset = random.nextFloat() * 10f
                        FloatArray(barCount) { i ->
                            val idx = i + offset
                            val s1 = kotlin.math.sin(idx * f1)
                            val s2 = kotlin.math.cos(idx * f2)
                            val s3 = kotlin.math.sin(idx * f3)
                            val noise = (random.nextFloat() * 0.22f)
                            val raw = (s1 * 0.38f + s2 * 0.24f + s3 * 0.14f + 0.65f + noise)
                            (raw * 0.68f).coerceIn(0.18f, 1.0f)
                        }
                    }
                }

                val isDark = LocalOtiumColors.current.isDark
                val playedBarColor = activeColor ?: MaterialTheme.colorScheme.primary
                val unplayedBarColor = if (isDark) Color(0x38FFFFFF) else Color(0x30101217)

                if (useSquiggly) {
                    val reduceMotion = com.otium.audio.ui.theme.rememberReduceMotionEnabled()
                    val wavePhase = if (isPlaying && !isDragging && !reduceMotion) {
                        val waveTransition = rememberInfiniteTransition(label = "squiggly_wave")
                        waveTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = (2.0 * Math.PI).toFloat(),
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 1200, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "squiggly_phase"
                        )
                    } else {
                        remember { mutableFloatStateOf(0f) }
                    }
                    val amplitudeDp by animateDpAsState(
                        targetValue = if (isPlaying && !isDragging) 3.2.dp else 0.dp,
                        animationSpec = tween(220),
                        label = "squiggly_amp"
                    )

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .align(Alignment.Center)
                    ) {
                        val centerY = size.height / 2f
                        val strokePx = with(density) { 3.2.dp.toPx() }
                        val ampPx = with(density) { amplitudeDp.toPx() }
                        val wavelengthPx = with(density) { 26.dp.toPx() }
                        val stepPx = with(density) { 2.5.dp.toPx() }
                        val playedEndX = thumbCenterPx.coerceIn(0f, size.width)

                        // Unplayed straight track
                        if (playedEndX < size.width) {
                            drawLine(
                                color = unplayedBarColor,
                                start = Offset(playedEndX, centerY),
                                end = Offset(size.width, centerY),
                                strokeWidth = strokePx,
                                cap = StrokeCap.Round
                            )
                        }

                        // Played squiggly sinusoidal path
                        if (playedEndX > 0f) {
                            val path = Path()
                            val twoPi = (2.0 * Math.PI).toFloat()
                            var x = 0f
                            val startY = centerY + ampPx * kotlin.math.sin(wavePhase.value)
                            path.moveTo(0f, startY)
                            while (x < playedEndX) {
                                x = (x + stepPx).coerceAtMost(playedEndX)
                                val angle = (x / wavelengthPx) * twoPi + wavePhase.value
                                val y = centerY + ampPx * kotlin.math.sin(angle)
                                path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                color = playedBarColor,
                                style = Stroke(
                                    width = strokePx,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                } else {
                    // 1. Subtle hairline baseline track
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .align(Alignment.Center)
                            .background(if (isDark) Color(0x1AFFFFFF) else Color(0x18000000))
                    )

                    // 2. Interactive Waveform Bars
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(waveformHeight)
                            .align(Alignment.Center)
                    ) {
                        val canvasH = size.height
                        val centerY = canvasH / 2f
                        val cornerRadius = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)
                        val minBarH = with(density) { 3.dp.toPx() }

                        for (i in 0 until barCount) {
                            val barLeft = i * barSlotPx
                            val barCenter = barLeft + barWidthPx / 2f
                            val peak = peaks.getOrElse(i) { 0.35f }
                            val barH = (peak * canvasH).coerceIn(minBarH, canvasH)
                            val top = centerY - barH / 2f

                            val isPlayed = barCenter <= thumbCenterPx
                            val barColor = if (isPlayed) playedBarColor else unplayedBarColor

                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(barLeft, top),
                                size = Size(barWidthPx, barH),
                                cornerRadius = cornerRadius
                            )
                        }
                    }
                }

                // 3. Tactile Thumb ("العتلة الاحترافية")
                val thumbLeftOffsetPx = (thumbCenterPx - currentThumbSizePx / 2f)
                    .roundToInt()
                    .coerceIn(0, (totalWidthPx - currentThumbSizePx).roundToInt().coerceAtLeast(0))

                Box(
                    modifier = Modifier
                        .offset { IntOffset(x = thumbLeftOffsetPx, y = 0) }
                        .align(Alignment.CenterStart)
                ) {
                    PlayerScrubberThumb(
                        isDragging = isDragging,
                        currentSize = currentThumbSize
                    )
                }
            }

            val isDark = LocalOtiumColors.current.isDark
            val activeTimeColor = if (isDark) Color.White else Color(0xFF101217)
            val jumpBtnBg = if (isDark) DarkSurfaceVariant else Color(0xFFEBEEF2)
            val jumpBtnBorder = DarkCardBorder
            val jumpBtnTextColor = if (isDark) Color.White else Color(0xFF101217)

            // Time & Quick Jump Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatDuration(displayedPosition),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isDragging) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp
                    ),
                    color = if (isDragging) activeTimeColor else TextSecondary
                )

                // Quick Seek Jump Controls: [-10 ث] and [+10 ث] with tactile spring
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val back10Interaction = remember { MutableInteractionSource() }
                    val isBack10Pressed by back10Interaction.collectIsPressedAsState()
                    val back10Scale by animateFloatAsState(
                        targetValue = if (isBack10Pressed) 0.88f else 1.0f,
                        animationSpec = OtiumMotion.ButtonSpring,
                        label = "back10_scale"
                    )

                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = back10Scale
                                scaleY = back10Scale
                            }
                            .clip(RoundedCornerShape(12.dp))
                            .background(jumpBtnBg)
                            .border(0.75.dp, jumpBtnBorder, RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = back10Interaction,
                                indication = null,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (onSeekBy != null) {
                                        onSeekBy(-10_000L)
                                    } else {
                                        onSeekTo((displayedPosition - 10_000L).coerceAtLeast(0L))
                                    }
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.seek_minus_10s),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            ),
                            color = jumpBtnTextColor
                        )
                    }

                    val fwd10Interaction = remember { MutableInteractionSource() }
                    val isFwd10Pressed by fwd10Interaction.collectIsPressedAsState()
                    val fwd10Scale by animateFloatAsState(
                        targetValue = if (isFwd10Pressed) 0.88f else 1.0f,
                        animationSpec = OtiumMotion.ButtonSpring,
                        label = "fwd10_scale"
                    )

                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = fwd10Scale
                                scaleY = fwd10Scale
                            }
                            .clip(RoundedCornerShape(12.dp))
                            .background(jumpBtnBg)
                            .border(0.75.dp, jumpBtnBorder, RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = fwd10Interaction,
                                indication = null,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (onSeekBy != null) {
                                        onSeekBy(10_000L)
                                    } else {
                                        onSeekTo((displayedPosition + 10_000L).coerceAtMost(durationMs))
                                    }
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.seek_plus_10s),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            ),
                            color = jumpBtnTextColor
                        )
                    }
                }

                Text(
                    text = formatDuration(durationMs),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = TextSecondary
                )
            }
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val minStr = if (minutes < 10) "0$minutes" else minutes.toString()
    val secStr = if (seconds < 10) "0$seconds" else seconds.toString()
    return "$minStr:$secStr"
}