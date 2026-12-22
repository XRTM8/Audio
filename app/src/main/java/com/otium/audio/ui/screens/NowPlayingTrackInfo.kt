package com.otium.audio.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otium.audio.R
import com.otium.audio.data.model.Song
import com.otium.audio.ui.theme.AccentGold
import com.otium.audio.ui.theme.DarkCardBorder
import com.otium.audio.ui.theme.DarkSurfaceContainer
import com.otium.audio.ui.theme.TextPrimary
import com.otium.audio.ui.theme.TextSecondary

@Composable
internal fun NowPlayingTrackInfo(
    song: Song,
    audioSpecs: String?,
    onOpenInspector: () -> Unit
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    AnimatedContent(
        targetState = song,
        transitionSpec = {
            if (targetState.id != initialState.id) {
                val dir = if (isRtl) -1 else 1
                (slideInHorizontally(
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    initialOffsetX = { fullWidth -> dir * fullWidth / 5 }
                ) + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        targetOffsetX = { fullWidth -> -dir * fullWidth / 5 }
                    ) + fadeOut(tween(160)))
            } else {
                fadeIn(tween(200)) togetherWith fadeOut(tween(160))
            }
        },
        label = "track_title_crossfade"
    ) { targetSong ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = targetSong.displayTitle,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    textDirection = TextDirection.ContentOrLtr
                ),
                color = TextPrimary,
                maxLines = 1,
                modifier = Modifier.basicMarquee()
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = buildString {
                    val cleanArtist = targetSong.artist.replace(Regex("[\\p{C}\\p{Z}]+"), " ").trim()
                    val cleanAlbum = targetSong.album.replace(Regex("[\\p{C}\\p{Z}]+"), " ").trim()

                    fun norm(s: String) = s.replace(Regex("[\\p{C}\\p{Z}|\\-_]+"), "").lowercase()
                    val isSame = norm(cleanArtist).isNotBlank() && norm(cleanArtist) == norm(cleanAlbum)

                    val unknownArtistLabel = stringResource(R.string.unknown_artist)
                    append(if (cleanArtist.isNotBlank()) cleanArtist else unknownArtistLabel)
                    if (cleanAlbum.isNotBlank() &&
                        !cleanAlbum.equals("<unknown>", ignoreCase = true) &&
                        !cleanAlbum.equals("unknown", ignoreCase = true) &&
                        !isSame
                    ) {
                        append("  •  ")
                        append(cleanAlbum)
                    }
                },
                style = MaterialTheme.typography.bodyMedium.copy(
                    textDirection = TextDirection.ContentOrLtr,
                    fontSize = 13.5.sp
                ),
                color = TextSecondary,
                maxLines = 1,
                modifier = Modifier.basicMarquee()
            )

            val rawSpecs = audioSpecs ?: ""
            val displaySpecs = rawSpecs
                .removePrefix("${targetSong.audioFormatBadge} • ")
                .removePrefix("${targetSong.audioFormatBadge} · ")
                .trim()
            val isLosslessOrHiRes = remember(targetSong, audioSpecs) {
                val badge = targetSong.audioFormatBadge.uppercase()
                val spec = (audioSpecs ?: "").uppercase()
                val isLossy = badge in listOf("MP3", "MPEG", "AAC", "OGG", "OPUS", "M4A") ||
                    spec.contains("MPEG") || spec.contains("MP3") || spec.contains("AAC") || spec.contains("VORBIS")
                val isLosslessCodec = badge in listOf("FLAC", "WAV", "ALAC", "AIFF", "DSD") ||
                    spec.contains("FLAC") || spec.contains("WAV") || spec.contains("DSD") || spec.contains("ALAC")
                val isHiResRate = spec.contains("96.0") || spec.contains("192.0") || spec.contains("88.2") ||
                    spec.contains("176.4") || spec.contains("384.0") || spec.contains("24-BIT") || spec.contains("32-BIT")

                !isLossy && (isLosslessCodec || isHiResRate)
            }

            if (displaySpecs.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(DarkSurfaceContainer.copy(alpha = 0.90f))
                        .border(0.5.dp, DarkCardBorder.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .clickable { onOpenInspector() }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Headphones,
                        contentDescription = null,
                        tint = AccentGold,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = displaySpecs,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.4.sp
                        ),
                        color = AccentGold.copy(alpha = 0.95f)
                    )
                    if (isLosslessOrHiRes) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(AccentGold.copy(alpha = 0.16f))
                                .border(0.75.dp, DarkCardBorder, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = song.audioFormatBadge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                ),
                                color = AccentGold
                            )
                        }
                    }
                }
            }
        }
    }
}
