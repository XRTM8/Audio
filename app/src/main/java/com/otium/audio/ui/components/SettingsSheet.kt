package com.otium.audio.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.otium.audio.R
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otium.audio.BuildConfig
import com.otium.audio.data.update.UpdateInfo
import com.otium.audio.data.update.UpdateInstaller
import com.otium.audio.data.update.UpdateManager
import com.otium.audio.data.update.UpdateState
import com.otium.audio.playback.BatteryOptimizationHelper
import com.otium.audio.ui.theme.AccentCyan
import com.otium.audio.ui.theme.AccentGold
import com.otium.audio.ui.theme.AccentTitaniumWhite
import com.otium.audio.ui.theme.DarkCardBorder
import com.otium.audio.ui.theme.DarkSheetBackground
import com.otium.audio.ui.theme.DarkSheetCard
import com.otium.audio.ui.theme.DarkSheetCardBorder
import com.otium.audio.ui.theme.DarkSheetScrim
import com.otium.audio.ui.theme.DarkSurface
import com.otium.audio.ui.theme.DarkSurfaceContainer
import com.otium.audio.ui.theme.DarkSurfaceVariant
import com.otium.audio.ui.theme.ErrorRed
import com.otium.audio.ui.theme.LocalOtiumColors
import com.otium.audio.ui.theme.SuccessGreen
import com.otium.audio.ui.theme.TextPrimary
import com.otium.audio.ui.theme.TextSecondary
import com.otium.audio.ui.theme.horizontalFadingEdge
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    trackCount: Int,
    availableUpdate: UpdateInfo?,
    isDarkMode: Boolean = true,
    onToggleDarkMode: () -> Unit = {},
    isSkipSilenceEnabled: Boolean = false,
    onToggleSkipSilence: (Boolean) -> Unit = {},
    isHiResFloatEnabled: Boolean = false,
    onToggleHiResFloat: (Boolean) -> Unit = {},
    isAutoPreAmpEnabled: Boolean = true,
    onToggleAutoPreAmp: (Boolean) -> Unit = {},
    isLoudnessNormalizationEnabled: Boolean = false,
    onToggleLoudnessNormalization: (Boolean) -> Unit = {},
    isCrossfeedEnabled: Boolean = false,
    onToggleCrossfeed: (Boolean) -> Unit = {},
    crossfadeSeconds: Int = 0,
    onSetCrossfadeSeconds: (Int) -> Unit = {},
    isResumeOnHeadsetConnect: Boolean = false,
    onToggleResumeOnHeadsetConnect: (Boolean) -> Unit = {},
    minDurationSeconds: Int = 0,
    onSetMinDurationSeconds: (Int) -> Unit = {},
    onExportBackup: ((String?) -> Unit) -> Unit = {},
    onImportBackup: (String, (Boolean) -> Unit) -> Unit = { _, _ -> },
    isScanning: Boolean = false,
    onRescanLibrary: () -> Unit = {},
    onOpenEqualizer: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val globalUpdateState by UpdateManager.state.collectAsState()
    val isCheckingUpdate = globalUpdateState is UpdateState.Checking
    val updateResultText = when (globalUpdateState) {
        is UpdateState.UpToDate -> stringResource(R.string.settings_up_to_date)
        is UpdateState.Available -> stringResource(
            R.string.settings_update_available_fmt,
            (globalUpdateState as UpdateState.Available).info.versionName
        )
        else -> null
    }
    val latestFoundUpdate: UpdateInfo? = when (val st = globalUpdateState) {
        is UpdateState.Available -> st.info
        is UpdateState.Downloading -> st.info
        is UpdateState.ReadyToInstall -> st.info
        is UpdateState.Error -> st.info
        else -> availableUpdate
    }
    val isDownloading = globalUpdateState is UpdateState.Downloading
    val downloadProgress = (globalUpdateState as? UpdateState.Downloading)?.progress ?: 0
    val readyApk = (globalUpdateState as? UpdateState.ReadyToInstall)?.apkFile
    val updateProblem = (globalUpdateState as? UpdateState.Error)?.message
    var backupStatusText by remember { mutableStateOf<String?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val jsonString = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader().use { it.readText() }
                    }
                }.getOrNull()

                if (jsonString.isNullOrBlank()) {
                    backupStatusText = context.getString(R.string.settings_backup_read_failed)
                } else {
                    onImportBackup(jsonString) { success ->
                        backupStatusText = context.getString(if (success) R.string.settings_backup_restored else R.string.settings_backup_invalid)
                    }
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DarkSheetBackground,
        scrimColor = DarkSheetScrim,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = TextSecondary.copy(alpha = 0.4f),
                width = 36.dp,
                height = 4.dp
            )
        },
        modifier = modifier
    ) {
        val isDark = LocalOtiumColors.current.isDark
        val studioSwitchColors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = if (isDark) Color(0xFF8E8E93) else Color.White,
            uncheckedTrackColor = if (isDark) Color(0xFF222222) else Color(0xFFD6DBE4),
            uncheckedBorderColor = if (isDark) Color.Transparent else Color(0xFFCDD3DE)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp)
        ) {
            // ── Header ───────────────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    ),
                    color = TextPrimary
                )

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(DarkSurfaceVariant)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.close),
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // ── App Identity & Update Check Card ─────────────────────────────
            SettingsGroupCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DarkSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = AccentGold,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Otium Audio",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_version_fmt, BuildConfig.VERSION_NAME),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    SettingsActionPill(
                        label = stringResource(if (isCheckingUpdate) R.string.settings_checking else R.string.settings_check_update),
                        isLoading = isCheckingUpdate,
                        enabled = !isCheckingUpdate,
                        onClick = {
                            UpdateManager.checkForUpdates(context, force = true)
                        }
                    )
                }

                if (updateResultText != null && latestFoundUpdate == null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = updateResultText,
                        style = MaterialTheme.typography.bodySmall,
                        color = SuccessGreen
                    )
                }

                AnimatedVisibility(visible = latestFoundUpdate != null) {
                    latestFoundUpdate?.let { update ->
                        Column {
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AccentGold.copy(alpha = 0.12f))
                                    .border(1.dp, AccentGold.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.settings_update_available_fmt, update.versionName),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = AccentGold
                                    )
                                    if (update.releaseNotes.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = update.releaseNotes.take(220) + if (update.releaseNotes.length > 220) "..." else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            if (readyApk != null) {
                                                UpdateInstaller.install(context, readyApk)
                                            } else {
                                                UpdateManager.startDownload(context, update)
                                            }
                                        },
                                        enabled = !isDownloading,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AccentGold,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SystemUpdate,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            when {
                                                isDownloading -> stringResource(R.string.settings_downloading_pct, downloadProgress)
                                                readyApk != null -> stringResource(R.string.update_install_now)
                                                else -> stringResource(R.string.update_now)
                                            },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                    updateProblem?.let { message ->
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(message, style = MaterialTheme.typography.bodySmall, color = ErrorRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // ── Section: Appearance ──────────────────────────────────────────
            SettingsSectionLabel(stringResource(R.string.settings_section_appearance))
            SettingsGroupCard {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_dark_mode),
                    subtitle = stringResource(R.string.settings_dark_mode_sub),
                    checked = isDarkMode,
                    onCheckedChange = { onToggleDarkMode() },
                    switchColors = studioSwitchColors
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // ── Section: Library Management ──────────────────────────────────
            SettingsSectionLabel(stringResource(R.string.settings_section_library))
            val infiniteTransition = rememberInfiniteTransition(label = "rescan_rotation")
            val rotationAngle by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1000, easing = LinearEasing)
                ),
                label = "rescan_angle"
            )

            SettingsGroupCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = stringResource(R.string.settings_index_audio),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_indexed_count_fmt, trackCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    SettingsActionPill(
                        label = stringResource(if (isScanning) R.string.settings_scanning else R.string.settings_scan_now),
                        icon = Icons.Default.Refresh,
                        iconRotation = if (isScanning) rotationAngle else 0f,
                        enabled = !isScanning,
                        onClick = onRescanLibrary
                    )
                }

                SettingsCardDivider()

                Text(
                    text = stringResource(R.string.settings_filter_short),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.settings_filter_short_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingsSegmentedRow(
                    options = listOf(0 to stringResource(R.string.settings_duration_all), 10 to stringResource(R.string.settings_seconds_fmt, 10), 30 to stringResource(R.string.settings_seconds_fmt, 30), 60 to stringResource(R.string.settings_seconds_fmt, 60)),
                    selectedValue = minDurationSeconds,
                    onSelect = onSetMinDurationSeconds
                )

                SettingsCardDivider()

                Text(
                    text = stringResource(R.string.settings_backup),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.settings_backup_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsActionPill(
                        label = stringResource(R.string.settings_export),
                        icon = Icons.Default.Share,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onExportBackup { json ->
                                if (!json.isNullOrBlank()) {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/json"
                                        putExtra(Intent.EXTRA_SUBJECT, "otium_backup.json")
                                        putExtra(Intent.EXTRA_TEXT, json)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.settings_save_backup_chooser)))
                                    backupStatusText = context.getString(R.string.settings_backup_exported)
                                } else {
                                    backupStatusText = context.getString(R.string.settings_backup_export_failed)
                                }
                            }
                        }
                    )
                    SettingsActionPill(
                        label = stringResource(R.string.settings_restore),
                        icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                        iconTint = AccentCyan,
                        modifier = Modifier.weight(1f),
                        onClick = { filePickerLauncher.launch("application/json") }
                    )
                }

                if (backupStatusText != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = backupStatusText ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (backupStatusText!!.contains("✓")) SuccessGreen else ErrorRed
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // ── Section: Audio Engine & Playback ─────────────────────────────
            SettingsSectionLabel(stringResource(R.string.settings_section_audio_engine))
            SettingsGroupCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            onDismiss()
                            onOpenEqualizer()
                        }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(imageVector = Icons.Default.Equalizer, contentDescription = null, tint = AccentGold)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_eq_title),
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                                color = TextPrimary
                            )
                            Text(
                                text = stringResource(R.string.settings_eq_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                SettingsCardDivider()

                SettingsSwitchRow(
                    title = stringResource(R.string.settings_skip_silence),
                    subtitle = stringResource(R.string.settings_skip_silence_sub),
                    checked = isSkipSilenceEnabled,
                    onCheckedChange = onToggleSkipSilence,
                    switchColors = studioSwitchColors
                )

                SettingsCardDivider()

                SettingsSwitchRow(
                    title = stringResource(R.string.settings_hires_float),
                    subtitle = stringResource(R.string.settings_hires_float_sub),
                    checked = isHiResFloatEnabled,
                    onCheckedChange = onToggleHiResFloat,
                    switchColors = studioSwitchColors
                )

                SettingsCardDivider()

                SettingsSwitchRow(
                    title = stringResource(R.string.settings_loudness_norm),
                    subtitle = stringResource(R.string.settings_loudness_norm_sub),
                    checked = isLoudnessNormalizationEnabled,
                    onCheckedChange = onToggleLoudnessNormalization,
                    switchColors = studioSwitchColors
                )

                SettingsCardDivider()

                Text(
                    text = stringResource(R.string.settings_crossfade),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.settings_crossfade_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingsSegmentedRow(
                    options = listOf(0 to stringResource(R.string.settings_disabled), 2 to stringResource(R.string.settings_seconds_fmt, 2), 4 to stringResource(R.string.settings_seconds_fmt, 4), 6 to stringResource(R.string.settings_seconds_fmt, 6)),
                    selectedValue = crossfadeSeconds,
                    onSelect = onSetCrossfadeSeconds
                )

                SettingsCardDivider()

                SettingsSwitchRow(
                    title = stringResource(R.string.settings_resume_headset),
                    subtitle = stringResource(R.string.settings_resume_headset_sub),
                    checked = isResumeOnHeadsetConnect,
                    onCheckedChange = onToggleResumeOnHeadsetConnect,
                    switchColors = studioSwitchColors
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // ── Section: Visual Studios ─────────────────────────────────────
            SettingsSectionLabel(stringResource(R.string.settings_section_visual_studios))
            val isSquigglyEnabled by com.otium.audio.ui.theme.VisualStudiosPreferences
                .isSquigglyScrubber(context)
                .collectAsState()
            val isAdaptiveThemeEnabled by com.otium.audio.ui.theme.VisualStudiosPreferences
                .isAdaptiveTheme(context)
                .collectAsState()
            val activeThemePreset by com.otium.audio.ui.theme.VisualStudiosPreferences
                .themePreset(context)
                .collectAsState()
            SettingsGroupCard {
                Text(
                    text = stringResource(R.string.theme_palette_title),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalFadingEdge(18.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val presetNames = mapOf(
                        com.otium.audio.ui.theme.OtiumThemePreset.OLED_STUDIO to stringResource(R.string.theme_oled_studio),
                        com.otium.audio.ui.theme.OtiumThemePreset.MIDNIGHT_SAPPHIRE to stringResource(R.string.theme_midnight_sapphire),
                        com.otium.audio.ui.theme.OtiumThemePreset.CRIMSON_VELVET to stringResource(R.string.theme_crimson_velvet),
                        com.otium.audio.ui.theme.OtiumThemePreset.EMERALD_FOREST to stringResource(R.string.theme_emerald_forest),
                        com.otium.audio.ui.theme.OtiumThemePreset.AMBER_CAMPFIRE to stringResource(R.string.theme_amber_campfire),
                        com.otium.audio.ui.theme.OtiumThemePreset.ROSE_QUARTZ to stringResource(R.string.theme_rose_quartz),
                        com.otium.audio.ui.theme.OtiumThemePreset.MATERIAL_YOU to stringResource(R.string.theme_material_you)
                    )
                    com.otium.audio.ui.theme.OtiumThemePreset.entries.forEach { preset ->
                        val isSelected = activeThemePreset == preset
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    com.otium.audio.ui.theme.VisualStudiosPreferences.setThemePreset(context, preset)
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(preset.previewSurface)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) preset.previewAccent else DarkCardBorder,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(preset.previewAccent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = if (preset == com.otium.audio.ui.theme.OtiumThemePreset.ROSE_QUARTZ) Color.White else Color.Black,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = presetNames[preset] ?: preset.name,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 10.5.sp
                                ),
                                color = if (isSelected) MaterialTheme.colorScheme.primary else TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
                SettingsCardDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_squiggly_scrubber),
                    subtitle = stringResource(R.string.settings_squiggly_scrubber_sub),
                    checked = isSquigglyEnabled,
                    onCheckedChange = { enabled ->
                        com.otium.audio.ui.theme.VisualStudiosPreferences.setSquigglyScrubber(context, enabled)
                    },
                    switchColors = studioSwitchColors
                )
                SettingsCardDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_adaptive_theme),
                    subtitle = stringResource(R.string.settings_adaptive_theme_sub),
                    checked = isAdaptiveThemeEnabled,
                    onCheckedChange = { enabled ->
                        com.otium.audio.ui.theme.VisualStudiosPreferences.setAdaptiveTheme(context, enabled)
                    },
                    switchColors = studioSwitchColors
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // ── Section: System & About ──────────────────────────────────────
            SettingsSectionLabel(stringResource(R.string.settings_section_system))
            val isBatteryExempt = remember { BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context) }
            SettingsGroupCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (!isBatteryExempt) {
                                BatteryOptimizationHelper.requestIgnoreBatteryOptimization(context)
                            }
                        }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = stringResource(if (isBatteryExempt) R.string.settings_battery_exempt else R.string.settings_battery_allow),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                            color = if (isBatteryExempt) SuccessGreen else TextPrimary
                        )
                        Text(
                            text = stringResource(if (isBatteryExempt) R.string.settings_battery_exempt_sub else R.string.settings_battery_allow_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    if (!isBatteryExempt) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = AccentGold,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                SettingsCardDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/XRTM8/Audio"))
                            context.startActivity(browserIntent)
                        }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_github_title),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                            color = TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.settings_github_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = AccentGold,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp
        ),
        color = AccentGold,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsGroupCard(
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = DarkSheetCard,
        border = BorderStroke(1.dp, DarkSheetCardBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
private fun SettingsCardDivider() {
    Spacer(modifier = Modifier.height(12.dp))
    HorizontalDivider(thickness = 0.6.dp, color = DarkCardBorder.copy(alpha = 0.55f))
    Spacer(modifier = Modifier.height(12.dp))
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchColors: androidx.compose.material3.SwitchColors
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp),
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = switchColors
        )
    }
}

@Composable
private fun SettingsActionPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    iconTint: Color = AccentGold,
    iconRotation: Float = 0f,
    isLoading: Boolean = false,
    enabled: Boolean = true
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = DarkSurfaceContainer,
        border = BorderStroke(1.dp, DarkSheetCardBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = AccentGold
                )
                Spacer(modifier = Modifier.width(6.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier
                        .size(16.dp)
                        .then(if (iconRotation != 0f) Modifier.rotate(iconRotation) else Modifier)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingsSegmentedRow(
    options: List<Pair<Int, String>>,
    selectedValue: Int,
    onSelect: (Int) -> Unit
) {
    val isDark = LocalOtiumColors.current.isDark
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = selectedValue == value
            val pillBg = if (isSelected) {
                if (isDark) AccentTitaniumWhite else Color(0xFF0F1115)
            } else {
                if (isDark) DarkSurfaceContainer else Color(0xFFF1F4F8)
            }
            val pillBorder = if (isSelected) {
                if (isDark) AccentTitaniumWhite else Color(0xFF0F1115)
            } else {
                DarkSheetCardBorder
            }
            val pillTextColor = if (isSelected) {
                if (isDark) Color.Black else Color.White
            } else {
                TextSecondary
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(pillBg)
                    .border(1.dp, pillBorder, RoundedCornerShape(10.dp))
                    .clickable { onSelect(value) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = pillTextColor,
                    maxLines = 1
                )
            }
        }
    }
}
