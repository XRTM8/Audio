package com.otium.audio.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.otium.audio.R
import com.otium.audio.ui.theme.AccentGold
import com.otium.audio.ui.theme.TextSecondary

@Composable
internal fun NowPlayingQuickActionBar(
    showLyrics: Boolean,
    isEqualizerEnabled: Boolean,
    isSleepTimerActive: Boolean,
    onOpenQueue: () -> Unit,
    onToggleLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onOpenQueue) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                contentDescription = stringResource(R.string.cd_queue),
                tint = TextSecondary,
                modifier = Modifier.size(21.dp)
            )
        }
        IconButton(onClick = onToggleLyrics) {
            Icon(
                imageVector = Icons.Default.Lyrics,
                contentDescription = stringResource(R.string.cd_lyrics),
                tint = if (showLyrics) AccentGold else TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = onOpenEqualizer) {
            Icon(
                imageVector = Icons.Default.Equalizer,
                contentDescription = stringResource(R.string.cd_equalizer),
                tint = if (isEqualizerEnabled) AccentGold else TextSecondary,
                modifier = Modifier.size(21.dp)
            )
        }
        IconButton(onClick = onOpenSleepTimer) {
            Icon(
                imageVector = Icons.Default.Bedtime,
                contentDescription = stringResource(R.string.cd_sleep_timer),
                tint = if (isSleepTimerActive) AccentGold else TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
