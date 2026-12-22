package com.otium.audio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otium.audio.R
import com.otium.audio.playback.EqualizerState
import com.otium.audio.ui.theme.AccentCyan
import com.otium.audio.ui.theme.AccentTitaniumWhite
import com.otium.audio.ui.theme.DarkSheetCard
import com.otium.audio.ui.theme.DarkSheetCardBorder
import com.otium.audio.ui.theme.TextPrimary
import com.otium.audio.ui.theme.TextSecondary
import com.otium.audio.ui.theme.TextTertiary

@Composable
internal fun EqSpatialEffectsSection(
    state: EqualizerState,
    isDark: Boolean,
    eqSwitchColors: SwitchColors,
    onToggleEnabled: (Boolean) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onReverbChange: (Int) -> Unit,
    onReverbPresetChange: (String) -> Unit,
    onChorusChange: (Int) -> Unit,
    onClarityChange: (Int) -> Unit,
    onToggleCrossfeed: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(DarkSheetCard)
                .border(1.dp, DarkSheetCardBorder, RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.eq_bass_boost),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = AccentTitaniumWhite
                )
                Text(
                    text = "${state.bassBoostStrength / 10}%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        textDirection = TextDirection.Ltr
                    ),
                    color = if (state.bassBoostStrength > 0) AccentTitaniumWhite else TextSecondary
                )
            }
            Text(
                text = stringResource(R.string.eq_bass_filter),
                fontSize = 9.5.sp,
                color = TextTertiary
            )
            Spacer(modifier = Modifier.height(6.dp))
            StudioFaderSlider(
                value = state.bassBoostStrength.toFloat(),
                onValueChange = { onBassBoostChange(it.toInt()) },
                valueRange = 0f..1000f,
                enabled = state.isEnabled,
                isBipolar = false,
                activeColor = AccentTitaniumWhite
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(DarkSheetCard)
                .border(1.dp, DarkSheetCardBorder, RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.eq_virtualizer),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = AccentCyan
                )
                Text(
                    text = "${state.virtualizerStrength / 10}%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        textDirection = TextDirection.Ltr
                    ),
                    color = if (state.virtualizerStrength > 0) AccentCyan else TextSecondary
                )
            }
            Text(
                text = stringResource(R.string.eq_virtualizer_sub),
                fontSize = 9.5.sp,
                color = TextTertiary
            )
            Spacer(modifier = Modifier.height(6.dp))
            StudioFaderSlider(
                value = state.virtualizerStrength.toFloat(),
                onValueChange = { onVirtualizerChange(it.toInt()) },
                valueRange = 0f..1000f,
                enabled = state.isEnabled,
                isBipolar = false,
                activeColor = AccentCyan
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(DarkSheetCard)
            .border(1.dp, DarkSheetCardBorder, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text(
            text = stringResource(R.string.eq_spatial_fx),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = AccentTitaniumWhite
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.eq_reverb),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Text(
                text = "${state.reverbStrength}%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    textDirection = TextDirection.Ltr
                ),
                color = if (state.reverbStrength > 0) AccentTitaniumWhite else TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        val reverbLabels = mapOf(
            "Cabin" to stringResource(R.string.eq_reverb_cabin),
            "Studio" to stringResource(R.string.eq_reverb_studio),
            "Room" to stringResource(R.string.eq_reverb_room),
            "Hall" to stringResource(R.string.eq_reverb_hall),
            "Plate" to stringResource(R.string.eq_reverb_plate)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("Cabin", "Studio", "Room", "Hall", "Plate").forEach { preset ->
                val isSelected = state.reverbPreset == preset
                FilterChip(
                    selected = isSelected,
                    onClick = { onReverbPresetChange(preset) },
                    label = { Text(reverbLabels[preset] ?: preset, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AccentTitaniumWhite,
                        selectedLabelColor = if (isDark) Color.Black else Color.White,
                        containerColor = if (isDark) Color(0x18FFFFFF) else Color(0xFFEBEEF2),
                        labelColor = TextSecondary
                    ),
                    shape = RoundedCornerShape(8.dp)
                )
            }
        }

        StudioFaderSlider(
            value = state.reverbStrength.toFloat(),
            onValueChange = { onReverbChange(it.toInt()) },
            valueRange = 0f..100f,
            enabled = state.isEnabled,
            isBipolar = false,
            activeColor = AccentTitaniumWhite
        )

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(thickness = 0.5.dp, color = DarkSheetCardBorder.copy(alpha = 0.35f))
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.eq_chorus),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Text(
                text = "${state.chorusStrength}%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    textDirection = TextDirection.Ltr
                ),
                color = if (state.chorusStrength > 0) AccentCyan else TextSecondary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        StudioFaderSlider(
            value = state.chorusStrength.toFloat(),
            onValueChange = { onChorusChange(it.toInt()) },
            valueRange = 0f..100f,
            enabled = state.isEnabled,
            isBipolar = false,
            activeColor = AccentCyan
        )

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(thickness = 0.5.dp, color = DarkSheetCardBorder.copy(alpha = 0.35f))
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.eq_clarity),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.eq_clarity_sub),
                    fontSize = 10.sp,
                    color = TextTertiary
                )
            }
            Text(
                text = "${state.clarityStrength}%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    textDirection = TextDirection.Ltr
                ),
                color = if (state.clarityStrength > 0) AccentTitaniumWhite else TextSecondary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        StudioFaderSlider(
            value = state.clarityStrength.toFloat(),
            onValueChange = { onClarityChange(it.toInt()) },
            valueRange = 0f..100f,
            enabled = state.isEnabled,
            isBipolar = false,
            activeColor = AccentTitaniumWhite
        )

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(thickness = 0.5.dp, color = DarkSheetCardBorder.copy(alpha = 0.35f))
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = stringResource(R.string.eq_crossfeed),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.eq_crossfeed_sub),
                    fontSize = 10.sp,
                    color = TextTertiary
                )
            }
            Switch(
                checked = state.isCrossfeedEnabled,
                onCheckedChange = { isChecked ->
                    if (isChecked && !state.isEnabled) {
                        onToggleEnabled(true)
                    }
                    onToggleCrossfeed(isChecked)
                },
                colors = eqSwitchColors
            )
        }
    }
}
