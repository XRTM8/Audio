package com.otium.audio.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.stringResource
import com.otium.audio.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LyricsSheet(
    lyrics: TrackLyrics,
    positionFlow: StateFlow<Long>,
    onSeekTo: (Long) -> Unit,
    activeColor: Color = AccentGold,
    isLoading: Boolean = false,
    songTitle: String = "",
    artistName: String = "",
    onShareLyric: ((String) -> Unit)? = null,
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
    var quoteToShare by remember { mutableStateOf<String?>(null) }

    val activeIndex by remember(lyrics, positionFlow, manualOffsetMs) {
        positionFlow.map { pos ->
            lyrics.findActiveIndex(pos + manualOffsetMs)
        }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = lyrics.findActiveIndex(positionFlow.value + manualOffsetMs))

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
                val distance = if (lyrics.isSynced && activeIndex >= 0) abs(index - activeIndex) else 0
                val distanceAlpha = when {
                    !lyrics.isSynced -> 1f
                    isActive -> 1f
                    distance == 1 -> 0.65f
                    distance == 2 -> 0.42f
                    else -> 0.24f
                }
                val textColor by animateColorAsState(
                    targetValue = when {
                        !lyrics.isSynced -> com.otium.audio.ui.theme.LocalOtiumColors.current.textPrimary
                        isActive -> com.otium.audio.ui.theme.LocalOtiumColors.current.textPrimary
                        index < activeIndex -> TextTertiary.copy(alpha = distanceAlpha)
                        else -> TextSecondary.copy(alpha = distanceAlpha)
                    },
                    animationSpec = tween(260),
                    label = "lyric_color"
                )

                val lineBgColor by animateColorAsState(
                    targetValue = if (isActive) activeColor.copy(alpha = 0.14f) else Color.Transparent,
                    animationSpec = tween(260),
                    label = "lyric_bg"
                )

                val lineBorderColor by animateColorAsState(
                    targetValue = if (isActive) activeColor.copy(alpha = 0.32f) else Color.Transparent,
                    animationSpec = tween(260),
                    label = "lyric_border"
                )

                val haptic = LocalHapticFeedback.current
                val lineScale by animateFloatAsState(
                    targetValue = when {
                        isActive -> 1.05f
                        lyrics.isSynced && distance >= 3 -> 0.95f
                        else -> 1.0f
                    },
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
                        .clip(RoundedCornerShape(16.dp))
                        .background(lineBgColor)
                        .border(0.8.dp, lineBorderColor, RoundedCornerShape(16.dp))
                        .then(
                            if (lyrics.isSynced || onShareLyric != null) {
                                Modifier.combinedClickable(
                                    onClick = {
                                        if (lyrics.isSynced) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onSeekTo(line.timeMs)
                                        }
                                    },
                                    onLongClick = if (onShareLyric != null && line.text.isNotBlank()) {
                                        {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            quoteToShare = line.text
                                        }
                                    } else null
                                )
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

        // Top & Bottom Flow Fade Scrims (Mochy / Apple Music style)
        val fadeColor = com.otium.audio.ui.theme.LocalOtiumColors.current.surface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(fadeColor, Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, fadeColor)))
        )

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

        // Stylized Share Lyric Card Dialog (Mochy-Music / Opentune style)
        quoteToShare?.let { quote ->
            AlertDialog(
                onDismissRequest = { quoteToShare = null },
                containerColor = DarkSheetCard,
                title = null,
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        activeColor.copy(alpha = 0.28f),
                                        DarkSheetCard
                                    )
                                )
                            )
                            .border(1.dp, activeColor.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "“$quote”",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            lineHeight = 26.sp
                        )
                        if (songTitle.isNotBlank()) {
                            Text(
                                text = if (artistName.isNotBlank()) "$songTitle • $artistName" else songTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = activeColor
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onShareLyric?.invoke(quote)
                            quoteToShare = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = activeColor)
                    ) {
                        Text(stringResource(R.string.lyrics_share_quote), fontWeight = FontWeight.Bold, color = Color.Black)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { quoteToShare = null }) {
                        Text(stringResource(R.string.close), color = TextSecondary)
                    }
                }
            )
        }
    }
}
