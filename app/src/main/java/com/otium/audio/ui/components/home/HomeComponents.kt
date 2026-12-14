package com.otium.audio.ui.components.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import com.otium.audio.ui.theme.OtiumMotion
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.otium.audio.R
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otium.audio.data.update.UpdateInfo
import com.otium.audio.ui.theme.AccentGold
import com.otium.audio.ui.theme.DarkCardBorder
import com.otium.audio.ui.theme.DarkSurfaceContainer
import com.otium.audio.ui.theme.LocalOtiumColors
import com.otium.audio.ui.theme.ErrorRed
import com.otium.audio.ui.theme.TextPrimary
import com.otium.audio.ui.theme.TextSecondary
import com.otium.audio.ui.theme.TextTertiary
import com.otium.audio.ui.viewmodel.LibraryTab

/**
 * Sleek circular action button for the top navigation bar.
 * Replaces loose, cluttered icon buttons with calibrated studio glass controls.
 */
@Composable
private fun TopBarActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = TextSecondary,
    isActive: Boolean = false,
    showIndicatorDot: Boolean = false,
    indicatorColor: Color = AccentGold
) {
    val isDark = LocalOtiumColors.current.isDark
    val bg = if (isActive) {
        if (isDark) Color(0x24FFFFFF) else Color(0xFF0F1115)
    } else {
        if (isDark) Color(0x0EFFFFFF) else Color.White
    }
    val border = if (isActive) {
        if (isDark) Color(0x40FFFFFF) else Color(0xFF0F1115)
    } else {
        DarkCardBorder
    }
    val iconTint = if (isActive) {
        if (isDark) TextPrimary else Color.White
    } else {
        if (isDark) tint else TextPrimary
    }

    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val btnScale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1.0f,
        animationSpec = OtiumMotion.ButtonSpring,
        label = "top_btn_scale"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = btnScale
                scaleY = btnScale
            }
            .size(44.dp)
            .clip(CircleShape)
            .background(bg)
            .border(
                width = 1.dp,
                color = border,
                shape = CircleShape
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(19.dp)
        )

        if (showIndicatorDot) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp, end = 4.dp)
                    .size(6.dp)
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(indicatorColor)
            )
        }
    }
}

@Composable
fun HomeTopBar(
    titleText: String,
    availableUpdate: UpdateInfo?,
    showTrackActions: Boolean = true,
    onOpenSettings: () -> Unit,
    onOpenSort: () -> Unit = {},
    onStartSelection: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = titleText,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                letterSpacing = (-0.2).sp
            ),
            color = TextPrimary,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showTrackActions) {
                TopBarActionButton(
                    icon = Icons.Default.Check,
                    contentDescription = stringResource(R.string.cd_multi_select),
                    onClick = onStartSelection
                )

                TopBarActionButton(
                    icon = Icons.AutoMirrored.Filled.Sort,
                    contentDescription = stringResource(R.string.cd_sort),
                    onClick = onOpenSort
                )
            }

            TopBarActionButton(
                icon = Icons.Default.Settings,
                contentDescription = stringResource(R.string.cd_settings),
                onClick = onOpenSettings,
                showIndicatorDot = availableUpdate != null,
                indicatorColor = AccentGold
            )
        }
    }
}

@Composable
fun SelectionTopBar(
    selectedCount: Int,
    totalCount: Int,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
    onShareSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f, fill = false)) {
            IconButton(onClick = onClearSelection) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close Selection",
                    tint = TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column {
                Text(
                    text = if (selectedCount == 0) stringResource(R.string.selection_choose_tracks) else stringResource(R.string.selection_count_selected, selectedCount),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1
                )
                if (totalCount > 0) {
                    Text(
                        text = stringResource(R.string.selection_of_total, totalCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            // Select All
            IconButton(onClick = onSelectAll, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Select All",
                    tint = if (selectedCount == totalCount && totalCount > 0) AccentGold else TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Add to Playlist
            IconButton(
                onClick = onAddToPlaylist,
                enabled = selectedCount > 0,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                    contentDescription = "Add to Playlist",
                    tint = if (selectedCount > 0) AccentGold else TextTertiary.copy(alpha = 0.4f),
                    modifier = Modifier.size(22.dp)
                )
            }

            // Play Next
            IconButton(
                onClick = onPlayNext,
                enabled = selectedCount > 0,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = "Play Next",
                    tint = if (selectedCount > 0) AccentGold else TextTertiary.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp)
                )
            }

            // Share
            IconButton(
                onClick = onShareSelected,
                enabled = selectedCount > 0,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Share",
                    tint = if (selectedCount > 0) AccentGold else TextTertiary.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp)
                )
            }

            // Delete
            IconButton(
                onClick = onDeleteSelected,
                enabled = selectedCount > 0,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete Selected",
                    tint = if (selectedCount > 0) ErrorRed else TextTertiary.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun HomeSearchBar(
    query: String,
    placeholderText: String,
    onQueryChanged: (String) -> Unit,
    focusManager: FocusManager,
    modifier: Modifier = Modifier
) {
    val isDark = LocalOtiumColors.current.isDark
    val containerColor = if (isDark) Color(0xFF0E0E12) else Color(0xFFF3F5F8)
    val borderColor = if (query.isNotEmpty()) {
        if (isDark) Color(0x38FFFFFF) else Color(0x35000000)
    } else {
        DarkCardBorder
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                Text(
                    text = placeholderText,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = TextSecondary.copy(alpha = 0.65f),
                    maxLines = 1
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChanged,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.5.sp,
                    color = TextPrimary
                ),
                cursorBrush = SolidColor(TextPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable { onQueryChanged("") },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear",
                    tint = TextSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
fun HomeFilterPills(
    selectedTab: LibraryTab,
    isLibrarySection: Boolean,
    onTabSelected: (LibraryTab) -> Unit,
    haptic: HapticFeedback,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val filterPills = remember(isLibrarySection) {
            if (isLibrarySection) {
                listOf(
                    LibraryTab.ARTISTS to R.string.tab_artists,
                    LibraryTab.ALBUMS to R.string.tab_albums,
                    LibraryTab.PLAYLISTS to R.string.tab_playlists,
                    LibraryTab.FOLDERS to R.string.tab_folders
                )
            } else {
                listOf(
                    LibraryTab.TRACKS to R.string.tab_all,
                    LibraryTab.FAVORITES to R.string.tab_favorites,
                    LibraryTab.RECENTLY_ADDED to R.string.tab_recent
                )
            }
        }

        val isDark = LocalOtiumColors.current.isDark

        filterPills.forEach { (tab, labelRes) ->
            val label = stringResource(labelRes)
            val isSelected = selectedTab == tab

            val pillBg by animateColorAsState(
                targetValue = if (isSelected) {
                    if (isDark) Color.White else Color(0xFF0F1115)
                } else {
                    if (isDark) Color(0x0EFFFFFF) else Color(0xFFEFF2F7)
                },
                animationSpec = tween(140),
                label = "pill_bg"
            )

            val pillBorderColor by animateColorAsState(
                targetValue = if (isSelected) {
                    if (isDark) Color.White else Color(0xFF0F1115)
                } else {
                    DarkCardBorder
                },
                animationSpec = tween(140),
                label = "pill_border"
            )

            val textColor by animateColorAsState(
                targetValue = if (isSelected) {
                    if (isDark) Color.Black else Color.White
                } else TextSecondary,
                animationSpec = tween(140),
                label = "pill_text"
            )

            val pillInteraction = remember { MutableInteractionSource() }
            val isPillPressed by pillInteraction.collectIsPressedAsState()
            val pillScale by animateFloatAsState(
                targetValue = if (isPillPressed) 0.92f else (if (isSelected) 1.04f else 1.0f),
                animationSpec = OtiumMotion.ButtonSpring,
                label = "pill_scale"
            )

            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = pillScale
                        scaleY = pillScale
                    }
                    .clip(CircleShape)
                    .background(pillBg)
                    .border(0.75.dp, pillBorderColor, CircleShape)
                    .clickable(
                        interactionSource = pillInteraction,
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTabSelected(tab)
                        }
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp
                    ),
                    color = textColor
                )
            }
        }
    }
}
