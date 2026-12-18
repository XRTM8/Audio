package com.otium.audio.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.Icons
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.otium.audio.R
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otium.audio.playback.EqualizerState
import com.otium.audio.ui.theme.AccentCyan
import com.otium.audio.ui.theme.AccentGold
import com.otium.audio.ui.theme.AccentTitaniumWhite
import com.otium.audio.ui.theme.DarkSheetBackground
import com.otium.audio.ui.theme.DarkSheetCard
import com.otium.audio.ui.theme.DarkSheetCardBorder
import com.otium.audio.ui.theme.DarkSheetScrim
import com.otium.audio.ui.theme.DarkSurface
import com.otium.audio.ui.theme.LocalOtiumColors
import com.otium.audio.ui.theme.SuccessGreen
import com.otium.audio.ui.theme.TextPrimary
import com.otium.audio.ui.theme.TextSecondary
import com.otium.audio.ui.theme.TextTertiary
import com.otium.audio.ui.theme.horizontalFadingEdge
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(
    state: EqualizerState,
    isPlaying: Boolean = true,
    onToggleEnabled: (Boolean) -> Unit,
    onBandLevelChange: (Short, Float) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onPresetSelected: (String) -> Unit,
    onPreAmpChange: (Float) -> Unit = {},
    onAutoPreAmpToggle: (Boolean) -> Unit = {},
    onReverbChange: (Int) -> Unit = {},
    onReverbPresetChange: (String) -> Unit = {},
    onChorusChange: (Int) -> Unit = {},
    onClarityChange: (Int) -> Unit = {},
    onToggleCrossfeed: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val notchInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DarkSheetBackground,
        scrimColor = DarkSheetScrim,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = TextTertiary.copy(alpha = 0.5f),
                width = 36.dp,
                height = 4.dp
            )
        },
        modifier = modifier.padding(top = notchInset + 6.dp)
    ) {
        val isDark = LocalOtiumColors.current.isDark
        val eqSwitchColors = SwitchDefaults.colors(
            checkedThumbColor = if (isDark) Color.Black else Color.White,
            checkedTrackColor = if (isDark) Color.White else Color(0xFF0F1115),
            uncheckedThumbColor = if (isDark) Color(0xFF8E8E93) else Color.White,
            uncheckedTrackColor = if (isDark) Color(0xFF222222) else Color(0xFFD6DBE4),
            uncheckedBorderColor = Color.Transparent
        )

        var selectedStudioTab by remember { mutableIntStateOf(0) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp)
        ) {
            // ── 1. Clean Studio Header ────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.eq_studio_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        ),
                        color = TextPrimary,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (state.isEnabled) SuccessGreen.copy(alpha = 0.16f)
                                else TextSecondary.copy(alpha = 0.14f)
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = stringResource(if (state.isEnabled) R.string.eq_state_enabled else R.string.eq_state_bypassed),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.isEnabled) SuccessGreen else TextSecondary
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = state.isEnabled,
                        onCheckedChange = onToggleEnabled,
                        colors = eqSwitchColors
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = stringResource(R.string.close), tint = TextSecondary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // ── 2-Tab Studio Segmented Control ────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(DarkSheetCard)
                    .border(1.dp, DarkSheetCardBorder, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(stringResource(R.string.eq_tab_eq) to 0, stringResource(R.string.eq_tab_fx) to 1).forEach { (tabLabel, tabIdx) ->
                    val isTabSelected = selectedStudioTab == tabIdx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isTabSelected) {
                                    if (isDark) Color.White else Color(0xFF0F1115)
                                } else Color.Transparent
                            )
                            .clickable { selectedStudioTab = tabIdx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tabLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isTabSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.5.sp
                            ),
                            color = if (isTabSelected) {
                                if (isDark) Color.Black else Color.White
                            } else TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (selectedStudioTab == 0) {

            // ── 2. Presets & Instant Flat Reset Strip ─────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalFadingEdge(18.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Compact Instant Reset Icon Button + Always-Visible AutoEq Import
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
                val autoEqLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        val text = runCatching {
                            eqContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        }.getOrNull()
                        val gains = text?.let { com.otium.audio.audio.dsp.AutoEqParser.parseTo10BandGains(it) }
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

                // Studio Acoustic Presets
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

            Spacer(modifier = Modifier.height(12.dp))

            // ── 3. Mastering Response Curve & Real-Time Spectrum Card ─────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DarkSheetCard)
                    .border(1.dp, DarkSheetCardBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (state.isEnabled) SuccessGreen else TextTertiary)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.eq_response_spectrum),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.3.sp
                            ),
                            color = AccentTitaniumWhite
                        )
                    }
                    Text(
                        text = "+15 / -15 dB",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        color = TextTertiary
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                StudioMasteringVisualizer(
                    bands = state.bands,
                    bassBoostStrength = state.bassBoostStrength,
                    isPlaying = isPlaying,
                    isEnabled = state.isEnabled,
                    accentColor = AccentTitaniumWhite,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ── 4. Multi-Channel 10-Band Studio Mixing Console Card ───────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DarkSheetCard)
                    .border(1.dp, DarkSheetCardBorder, RoundedCornerShape(16.dp))
                    .padding(top = 12.dp, bottom = 10.dp, start = 8.dp, end = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.eq_frequency_bands),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = AccentTitaniumWhite,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.eq_double_tap_reset),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = TextTertiary,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 10-Channel Console (all 10 bands L->R without horizontal scroll)
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        state.bands.forEach { band ->
                            val freqLabel = if (band.centerFreqHz >= 1000) {
                                if (band.centerFreqHz % 1000 == 0) {
                                    "${band.centerFreqHz / 1000}k"
                                } else {
                                    String.format(Locale.US, "%.1fk", band.centerFreqHz / 1000f)
                                }
                            } else {
                                "${band.centerFreqHz}"
                            }

                            val safeMin = if (band.minDb < band.maxDb) band.minDb else -15f
                            val safeMax = if (band.minDb < band.maxDb) band.maxDb else 15f

                            StudioVerticalFader(
                                value = band.levelDb.coerceIn(safeMin, safeMax),
                                onValueChange = { onBandLevelChange(band.bandIndex, it) },
                                freqLabel = freqLabel,
                                valueRange = safeMin..safeMax,
                                centerDetent = 0f,
                                enabled = state.isEnabled,
                                activeColor = AccentTitaniumWhite,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ── 5. Master Pre-Amp & Dynamic Headroom Card ─────────────────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DarkSheetCard)
                    .border(1.dp, DarkSheetCardBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.eq_preamp),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = AccentTitaniumWhite
                    )
                    Text(
                        text = String.format(Locale.US, "%+.1f dB", state.preAmpDb),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        color = if (state.preAmpDb != 0f) AccentTitaniumWhite else TextSecondary
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                StudioFaderSlider(
                    value = state.preAmpDb,
                    onValueChange = onPreAmpChange,
                    valueRange = -10f..10f,
                    enabled = state.isEnabled,
                    isBipolar = true,
                    centerDetent = 0f,
                    activeColor = AccentTitaniumWhite
                )

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(thickness = 0.5.dp, color = DarkSheetCardBorder.copy(alpha = 0.35f))
                Spacer(modifier = Modifier.height(8.dp))

                // Auto-Headroom Protection Switch & Status
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = stringResource(R.string.eq_auto_headroom),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = if (state.isAutoPreAmpEnabled && state.effectivePreAmpDb != state.preAmpDb) {
                                String.format(
                                    Locale.US,
                                    stringResource(R.string.eq_auto_headroom_active_fmt).format(state.effectivePreAmpDb),
                                    state.effectivePreAmpDb
                                )
                            } else {
                                stringResource(R.string.eq_auto_headroom_desc)
                            },
                            fontSize = 10.5.sp,
                            color = if (state.isAutoPreAmpEnabled && state.effectivePreAmpDb != state.preAmpDb) AccentCyan else TextTertiary
                        )
                    }

                    Switch(
                        checked = state.isAutoPreAmpEnabled,
                        onCheckedChange = onAutoPreAmpToggle,
                        colors = eqSwitchColors
                    )
                }
            }

            } else {

            // ── 6. Dynamic Acoustics & Spatial Processing Card ────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Bass Boost Card (75Hz Sub-Bass Peaking Filter)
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

                // 3D Spatial Virtualizer Card (Mid-Side Stereo Widening)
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

            // ── 7. Mastering FX & Room Acoustics Card ─────────────────────────────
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
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = AccentTitaniumWhite
                )

                Spacer(modifier = Modifier.height(10.dp))

                // 1. Reverb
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
                    listOf("Studio", "Room", "Hall", "Plate").forEach { preset ->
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

                // 2. CHORUS (الكورال وتكثيف النغمات)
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

                // 3. CLARITY & DE-HARSH (إخماد الحدة المؤذية 6.2kHz)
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

                // 4. NATURAL ACOUSTIC CROSSFEED (Headphone Staging)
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

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}
