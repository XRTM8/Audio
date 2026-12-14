package com.otium.audio.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import com.otium.audio.R
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otium.audio.data.lyrics.TrackLyrics
import com.otium.audio.ui.theme.AccentGold
import com.otium.audio.ui.theme.AccentTitaniumWhite
import com.otium.audio.ui.theme.DarkSheetCard
import com.otium.audio.ui.theme.DarkSheetCardBorder
import com.otium.audio.ui.theme.TextPrimary
import com.otium.audio.ui.theme.TextSecondary
import com.otium.audio.ui.theme.TextTertiary
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

@Composable
fun LyricsSheet(
    lyrics: TrackLyrics,
    positionFlow: StateFlow<Long>,
    onSeekTo: (Long) -> Unit,
    activeColor: Color = AccentGold,
    isLoading: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (isLoading && lyrics.lines.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = activeColor)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.lyrics_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
        return
    }

    if (lyrics.lines.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.lyrics_not_found),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.lyrics_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextTertiary,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    var manualOffsetMs by remember(lyrics) { mutableLongStateOf(0L) }

    val activeIndex by remember(lyrics, positionFlow, manualOffsetMs) {
        positionFlow.map { pos ->
            lyrics.findActiveIndex(pos + manualOffsetMs)
        }.distinctUntilChanged()
    }.collectAsState(initial = lyrics.findActiveIndex(positionFlow.value + manualOffsetMs))

    val listState = rememberLazyListState()

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && !listState.isScrollInProgress) {
            val targetScroll = (activeIndex - 1).coerceAtLeast(0)
            listState.animateScrollToItem(targetScroll)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item { Spacer(modifier = Modifier.height(64.dp)) }

            if (!lyrics.isSynced) {
                item {
                    Text(
                        text = stringResource(R.string.lyrics_unsynced_badge),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = activeColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(DarkSheetCard)
                            .border(1.dp, DarkSheetCardBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            itemsIndexed(
                items = lyrics.lines,
                key = { index, line -> "${index}_${line.timeMs}" }
            ) { index, line ->
                val isActive = lyrics.isSynced && index == activeIndex
                val textColor by animateColorAsState(
                    targetValue = when {
                        !lyrics.isSynced -> com.otium.audio.ui.theme.LocalOtiumColors.current.textPrimary
                        isActive -> com.otium.audio.ui.theme.LocalOtiumColors.current.textPrimary
                        index < activeIndex -> TextTertiary.copy(alpha = 0.35f)
                        else -> TextSecondary.copy(alpha = 0.55f)
                    },
                    animationSpec = tween(220),
                    label = "lyric_color"
                )

                val lineBgColor by animateColorAsState(
                    targetValue = if (isActive) com.otium.audio.ui.theme.LocalOtiumColors.current.surfaceElevated else Color.Transparent,
                    animationSpec = tween(220),
                    label = "lyric_bg"
                )

                val haptic = LocalHapticFeedback.current
                val lineScale by animateFloatAsState(
                    targetValue = if (isActive) 1.04f else 1.0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "lyric_scale"
                )

                val fontSize = if (isActive) 23.5.sp else 17.5.sp
                val fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = lineScale
                            scaleY = lineScale
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .background(lineBgColor)
                        .then(
                            if (lyrics.isSynced) {
                                Modifier.clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSeekTo(line.timeMs)
                                }
                            } else Modifier
                        )
                        .padding(vertical = 10.dp, horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = line.text,
                        fontSize = fontSize,
                        fontWeight = fontWeight,
                        color = textColor,
                        textAlign = TextAlign.Center,
                        lineHeight = 34.sp
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(100.dp)) }
        }

        // Floating Lyrics Sync Tuning Offset Pill (±0.5s)
        if (lyrics.isSynced) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(DarkSheetCard.copy(alpha = 0.94f))
                        .border(1.dp, DarkSheetCardBorder, RoundedCornerShape(24.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.lyrics_sync_calibration),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(DarkSheetCard)
                            .clickable { manualOffsetMs -= 500L }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.lyrics_offset_minus),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    val offsetFmt = stringResource(R.string.lyrics_offset_format)
                    Text(
                        text = if (manualOffsetMs == 0L) stringResource(R.string.lyrics_offset_zero) else String.format(Locale.getDefault(), offsetFmt, manualOffsetMs / 1000f),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (manualOffsetMs != 0L) AccentTitaniumWhite else TextSecondary,
                        modifier = Modifier.clickable { manualOffsetMs = 0L }
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(DarkSheetCard)
                            .clickable { manualOffsetMs += 500L }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.lyrics_offset_plus),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                }
            }
        }
    }
}
