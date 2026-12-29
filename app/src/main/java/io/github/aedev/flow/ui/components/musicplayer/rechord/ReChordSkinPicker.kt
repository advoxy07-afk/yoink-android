/*
 * Horizontal ReChord Now Playing skin & backdrop picker modal sheet.
 * Inspired by dabestakoh/ReChord's NowPlayingLayoutPicker (GPL-3.0).
 */
package io.github.aedev.flow.ui.components.musicplayer.rechord

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReChordSkinPickerSheet(
    config: ReChordPlayerConfig,
    accentColor: Color,
    onSelectSkin: (ReChordSkin) -> Unit,
    onSelectVinylFinish: (ReChordVinylFinish) -> Unit,
    onSelectBackdrop: (ReChordBackdropStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF101218),
        contentColor = Color.White,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Player Style",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                Text(
                    text = "ReChord × BitChord skins running natively on Flow's engine",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.62f),
                )
            }

            // Skin cards carousel
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ReChordSkin.entries.forEach { skin ->
                    val selected = config.skin == skin
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) accentColor.copy(alpha = 0.16f) else Color(0xFF191C24),
                        border =
                            BorderStroke(
                                width = if (selected) 1.6.dp else 0.8.dp,
                                color = if (selected) accentColor else Color.White.copy(alpha = 0.10f),
                            ),
                        modifier = Modifier.width(138.dp).clickable { onSelectSkin(skin) },
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) accentColor else Color.White.copy(alpha = 0.10f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = skinIcon(skin),
                                        contentDescription = skin.title,
                                        tint = if (selected) Color(0xFF0A0B0F) else Color.White,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = accentColor,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Text(
                                text = skin.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                            )
                            Text(
                                text = skin.subtitle,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = Color.White.copy(alpha = 0.62f),
                                maxLines = 2,
                            )
                        }
                    }
                }
            }

            // Wax finish picker when Vinyl is selected
            if (config.skin == ReChordSkin.VINYL) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "VINYL FINISH",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.58f),
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ReChordVinylFinish.entries.forEach { finish ->
                            FilterChip(
                                selected = config.vinylFinish == finish,
                                onClick = { onSelectVinylFinish(finish) },
                                label = { Text(finish.label) },
                                colors =
                                    FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accentColor.copy(alpha = 0.24f),
                                        selectedLabelColor = accentColor,
                                        labelColor = Color.White.copy(alpha = 0.80f),
                                    ),
                            )
                        }
                    }
                }
            }

            // Backdrop style selector
            if (config.skin != ReChordSkin.FLOW_CLASSIC) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "BACKDROP",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.58f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReChordBackdropStyle.entries.forEach { style ->
                            FilterChip(
                                selected = config.backdropStyle == style,
                                onClick = { onSelectBackdrop(style) },
                                label = { Text(style.label) },
                                colors =
                                    FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accentColor.copy(alpha = 0.24f),
                                        selectedLabelColor = accentColor,
                                        labelColor = Color.White.copy(alpha = 0.80f),
                                    ),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

private fun skinIcon(skin: ReChordSkin): ImageVector =
    when (skin) {
        ReChordSkin.DEFAULT -> Icons.Rounded.LibraryMusic
        ReChordSkin.VINYL -> Icons.Rounded.Album
        ReChordSkin.POSTER -> Icons.Rounded.Style
        ReChordSkin.TAPE_DECK -> Icons.Rounded.ViewCarousel
        ReChordSkin.SPEAKER -> Icons.Rounded.Speaker
        ReChordSkin.FLOW_CLASSIC -> Icons.Rounded.GraphicEq
    }
