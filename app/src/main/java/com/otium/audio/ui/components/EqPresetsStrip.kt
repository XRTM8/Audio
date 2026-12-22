package com.otium.audio.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otium.audio.R
import com.otium.audio.audio.dsp.AutoEqParser
import com.otium.audio.playback.EqualizerState
import com.otium.audio.ui.theme.AccentGold
import com.otium.audio.ui.theme.AccentTitaniumWhite
import com.otium.audio.ui.theme.DarkSheetCard
import com.otium.audio.ui.theme.DarkSheetCardBorder
import com.otium.audio.ui.theme.TextPrimary
import com.otium.audio.ui.theme.horizontalFadingEdge
import kotlinx.coroutines.launch

@Composable
internal fun EqPresetsStrip(
    state: EqualizerState,
    isDark: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onBandLevelChange: (Short, Float) -> Unit,
    onPresetSelected: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalFadingEdge(18.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(DarkSheetCard)
                .border(1.dp, DarkSheetCardBorder, CircleShape)
                .clickable { onPresetSelected("Flat") },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = stringResource(R.string.cd_reset),
                tint = AccentTitaniumWhite,
                modifier = Modifier.size(16.dp)
            )
        }

        val eqContext = LocalContext.current
        val eqScope = androidx.compose.runtime.rememberCoroutineScope()
        val autoEqLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                eqScope.launch {
                    val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            eqContext.contentResolver.openInputStream(uri)?.use { stream ->
                                com.otium.audio.data.io.BoundedTextReader.readStream(
                                    stream,
                                    com.otium.audio.data.io.BoundedTextReader.MAX_AUTOEQ_BYTES
                                )
                            }
                        }.getOrNull()
                    }
                    val gains = text?.let { AutoEqParser.parseTo10BandGains(it) }
                    if (gains != null) {
                        if (!state.isEnabled) onToggleEnabled(true)
                        gains.forEachIndexed { idx, db ->
                            if (idx < state.bands.size) {
                                onBandLevelChange(idx.toShort(), db)
                            }
                        }
                        Toast.makeText(eqContext, eqContext.getString(R.string.eq_autoeq_applied), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(eqContext, eqContext.getString(R.string.eq_autoeq_invalid), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        FilterChip(
            selected = false,
            onClick = { autoEqLauncher.launch(arrayOf("text/plain", "*/*")) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.FileOpen,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
            },
            label = {
                Text(
                    text = stringResource(R.string.eq_import_autoeq),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                containerColor = DarkSheetCard,
                labelColor = AccentGold,
                iconColor = AccentGold
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = false,
                borderColor = AccentGold.copy(alpha = 0.4f)
            ),
            shape = RoundedCornerShape(12.dp)
        )

        val presetLabels = mapOf(
            "Flat" to stringResource(R.string.eq_preset_flat),
            "Warm" to stringResource(R.string.eq_preset_warm),
            "Bass" to stringResource(R.string.eq_preset_bass),
            "Vocal" to stringResource(R.string.eq_preset_vocal),
            "Bright" to stringResource(R.string.eq_preset_bright),
            "Loudness" to stringResource(R.string.eq_preset_loudness),
            "Custom" to stringResource(R.string.eq_preset_custom)
        )

        state.presets.forEach { preset ->
            val isSelected = state.currentPreset == preset
            val label = presetLabels[preset] ?: preset

            FilterChip(
                selected = isSelected,
                onClick = { onPresetSelected(preset) },
                label = {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AccentTitaniumWhite,
                    selectedLabelColor = if (isDark) Color.Black else Color.White,
                    containerColor = DarkSheetCard,
                    labelColor = TextPrimary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = if (isSelected) AccentTitaniumWhite else DarkSheetCardBorder
                ),
                shape = RoundedCornerShape(12.dp)
            )
        }
    }
}
