/*
 * Horizontal ReChord Now Playing skin & per-stage appearance editor modal sheet.
 * Inspired by dabestakoh/ReChord's NowPlayingLayoutPicker & stage editors (GPL-3.0).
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
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReChordSkinPickerSheet(
    config: ReChordPlayerConfig,
    accentColor: Color,
    onSelectSkin: (ReChordSkin) -> Unit,
    onSelectVinylFinish: (ReChordVinylFinish) -> Unit,
    onSelectBackdrop: (ReChordBackdropStyle) -> Unit,
    onDismiss: () -> Unit,
    onUpdateConfig: (ReChordPlayerConfig.() -> ReChordPlayerConfig) -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val chipColors =
        FilterChipDefaults.filterChipColors(
            selectedContainerColor = accentColor.copy(alpha = 0.24f),
            selectedLabelColor = accentColor,
            labelColor = Color.White.copy(alpha = 0.80f),
        )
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
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Player Style & Appearance",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                Text(
                    text = "ReChord × BitChord skins running natively on Yoink's engine",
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

            // Stage-specific appearance editors
            when (config.skin) {
                ReChordSkin.VINYL -> {
                    EditorSectionLabel("VINYL WAX FINISH")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ReChordVinylFinish.entries.forEach { finish ->
                            FilterChip(
                                selected = config.vinylFinish == finish,
                                onClick = { onSelectVinylFinish(finish) },
                                label = { Text(finish.label) },
                                colors = chipColors,
                            )
                        }
                    }
                    EditorSectionLabel("TURNTABLE SPEED")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReChordVinylRpm.entries.forEach { rpm ->
                            FilterChip(
                                selected = config.vinylRpm == rpm,
                                onClick = { onUpdateConfig { copy(vinylRpm = rpm) } },
                                label = { Text(rpm.label) },
                                colors = chipColors,
                            )
                        }
                    }
                    EditorToggleRow(
                        label = "Specular sheen lighting",
                        checked = config.vinylSheenEnabled,
                        accentColor = accentColor,
                        onCheckedChange = { onUpdateConfig { copy(vinylSheenEnabled = it) } },
                    )
                    EditorToggleRow(
                        label = "Tonearm auto-lift on pause",
                        checked = config.vinylTonearmAutoLift,
                        accentColor = accentColor,
                        onCheckedChange = { onUpdateConfig { copy(vinylTonearmAutoLift = it) } },
                    )
                }

                ReChordSkin.TAPE_DECK -> {
                    EditorSectionLabel("CASSETTE SHELL FINISH")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ReChordTapeShell.entries.forEach { shell ->
                            FilterChip(
                                selected = config.tapeShell == shell,
                                onClick = { onUpdateConfig { copy(tapeShell = shell) } },
                                label = { Text(shell.label) },
                                colors = chipColors,
                            )
                        }
                    }
                    EditorSectionLabel("SPOOL STYLE")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReChordTapeSpoolStyle.entries.forEach { spool ->
                            FilterChip(
                                selected = config.tapeSpoolStyle == spool,
                                onClick = { onUpdateConfig { copy(tapeSpoolStyle = spool) } },
                                label = { Text(spool.label) },
                                colors = chipColors,
                            )
                        }
                    }
                }

                ReChordSkin.SPEAKER -> {
                    EditorSectionLabel("WOOFER CONE FINISH")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ReChordSpeakerCone.entries.forEach { cone ->
                            FilterChip(
                                selected = config.speakerCone == cone,
                                onClick = { onUpdateConfig { copy(speakerCone = cone) } },
                                label = { Text(cone.label) },
                                colors = chipColors,
                            )
                        }
                    }
                    EditorSliderRow(
                        label = "Excursion intensity",
                        valueText = "${(config.speakerExcursion * 100f).roundToInt()}%",
                        value = config.speakerExcursion,
                        range = 0.4f..1.6f,
                        accentColor = accentColor,
                        onValueChange = { onUpdateConfig { copy(speakerExcursion = it) } },
                    )
                }

                ReChordSkin.POSTER -> {
                    EditorSectionLabel("ARC FADE HEIGHT")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReChordPosterArcHeight.entries.forEach { arc ->
                            FilterChip(
                                selected = config.posterArcHeight == arc,
                                onClick = { onUpdateConfig { copy(posterArcHeight = arc) } },
                                label = { Text(arc.label) },
                                colors = chipColors,
                            )
                        }
                    }
                    EditorSliderRow(
                        label = "Expressive lyric scale",
                        valueText = "${(config.posterLyricScale * 100f).roundToInt()}%",
                        value = config.posterLyricScale,
                        range = 0.85f..1.35f,
                        accentColor = accentColor,
                        onValueChange = { onUpdateConfig { copy(posterLyricScale = it) } },
                    )
                }

                ReChordSkin.DEFAULT, ReChordSkin.FLOW_CLASSIC -> Unit
            }

            // Backdrop style selector
            if (config.skin != ReChordSkin.FLOW_CLASSIC) {
                EditorSectionLabel("BACKDROP")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReChordBackdropStyle.entries.forEach { style ->
                        FilterChip(
                            selected = config.backdropStyle == style,
                            onClick = { onSelectBackdrop(style) },
                            label = { Text(style.label) },
                            colors = chipColors,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun EditorSectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White.copy(alpha = 0.58f),
        letterSpacing = 0.7.sp,
    )
}

@Composable
private fun EditorToggleRow(
    label: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = Color.White.copy(alpha = 0.90f), fontSize = 14.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF0A0B0F),
                    checkedTrackColor = accentColor,
                ),
        )
    }
}

@Composable
private fun EditorSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, color = Color.White.copy(alpha = 0.90f), fontSize = 13.5.sp)
            Text(text = valueText, color = accentColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors =
                SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = Color.White.copy(alpha = 0.20f),
                ),
        )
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
