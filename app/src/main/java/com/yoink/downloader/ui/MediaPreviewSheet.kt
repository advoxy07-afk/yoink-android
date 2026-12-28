package com.yoink.downloader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.yoink.downloader.core.DownloadRequestSpec
import com.yoink.downloader.core.FormatChoice
import com.yoink.downloader.core.Formatters
import com.yoink.downloader.core.MediaKind
import com.yoink.downloader.core.MediaPreview
import com.yoink.downloader.core.RecommendationKind
import com.yoink.downloader.data.settings.YoinkSettings
import com.yoink.downloader.designsystem.YoinkBadge
import com.yoink.downloader.designsystem.YoinkColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaPreviewSheet(
    preview: MediaPreview,
    settings: YoinkSettings,
    quickMode: MediaKind,
    availableStorageBytes: Long,
    onDismiss: () -> Unit,
    onConfirmDownload: (DownloadRequestSpec) -> Unit,
    onConfirmPlaylist: (List<String>, FormatChoice, Boolean, Boolean, Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val defaultChoice = remember(preview, quickMode) {
        if (quickMode == MediaKind.AUDIO) {
            preview.choices.firstOrNull { it.kind == MediaKind.AUDIO }
        } else {
            preview.choices.firstOrNull { it.recommendation == RecommendationKind.RECOMMENDED }
        } ?: preview.choices.first()
    }

    var selectedChoice by remember(preview) { mutableStateOf(defaultChoice) }
    var embedMetadata by remember { mutableStateOf(settings.embedMetadata) }
    var embedThumbnail by remember { mutableStateOf(settings.embedThumbnail) }
    var embedSubtitles by remember { mutableStateOf(settings.embedSubtitles) }
    val selectedPlaylistIds = remember(preview) {
        mutableStateListOf<String>().apply {
            addAll(preview.playlistEntries.map { it.id })
        }
    }

    val lowStorage = selectedChoice.estimatedBytes != null &&
        availableStorageBytes > 0L &&
        selectedChoice.estimatedBytes!! > availableStorageBytes

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Media header
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!preview.thumbnailUrl.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(16.dp)),
                        ) {
                            AsyncImage(
                                model = preview.thumbnailUrl,
                                contentDescription = preview.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        YoinkBadge(
                            text = preview.platform,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        if (preview.durationSeconds > 0) {
                            YoinkBadge(Formatters.formatDuration(preview.durationSeconds))
                        }
                        if (preview.isPlaylist) {
                            YoinkBadge("${preview.playlistEntries.size} items")
                        }
                    }

                    Text(
                        text = preview.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = preview.creator,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Storage warning if needed
            if (lowStorage) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = YoinkColors.Warning.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, YoinkColors.Warning.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = YoinkColors.Warning)
                            Text(
                                text = "Low storage: ${Formatters.formatBytes(availableStorageBytes)} free.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Playlist selection controls
            if (preview.isPlaylist) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Playlist items (${selectedPlaylistIds.size}/${preview.playlistEntries.size})",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Row {
                            TextButton(onClick = {
                                selectedPlaylistIds.clear()
                                selectedPlaylistIds.addAll(preview.playlistEntries.map { it.id })
                            }) { Text("All") }
                            TextButton(onClick = { selectedPlaylistIds.clear() }) { Text("None") }
                        }
                    }
                }

                items(preview.playlistEntries, key = { it.id }) { item ->
                    val checked = selectedPlaylistIds.contains(item.id)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (checked) selectedPlaylistIds.remove(item.id)
                                else selectedPlaylistIds.add(item.id)
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (isChecked && !checked) selectedPlaylistIds.add(item.id)
                                    else if (!isChecked) selectedPlaylistIds.remove(item.id)
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (item.durationSeconds > 0) {
                                    Text(
                                        text = Formatters.formatDuration(item.durationSeconds),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Format selection
            item {
                Text(
                    text = "Choose quality & format",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            items(preview.choices, key = { it.id }) { choice ->
                val selected = choice.id == selectedChoice.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedChoice = choice },
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = choice.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (choice.recommendation != RecommendationKind.CUSTOM) {
                                    YoinkBadge(
                                        text = choice.recommendation.badge,
                                        containerColor = if (choice.recommendation == RecommendationKind.RECOMMENDED) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        contentColor = if (choice.recommendation == RecommendationKind.RECOMMENDED) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = choice.detail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Quick post-processing toggles
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Embed metadata & creator", style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = embedMetadata, onCheckedChange = { embedMetadata = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Embed cover thumbnail", style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = embedThumbnail, onCheckedChange = { embedThumbnail = it })
                    }
                    if (selectedChoice.kind == MediaKind.VIDEO &&
                        (preview.subtitleLanguages.isNotEmpty() || preview.hasAutoCaptions)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Embed subtitles (${preview.subtitleLanguages.firstOrNull() ?: "auto"})",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Switch(checked = embedSubtitles, onCheckedChange = { embedSubtitles = it })
                        }
                    }
                }
            }

            // CTA
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(0.42f)
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            if (preview.isPlaylist) {
                                val urls = preview.playlistEntries
                                    .filter { selectedPlaylistIds.contains(it.id) }
                                    .map { it.url }
                                onConfirmPlaylist(urls, selectedChoice, embedMetadata, embedThumbnail, embedSubtitles)
                            } else {
                                onConfirmDownload(
                                    DownloadRequestSpec(
                                        url = preview.url,
                                        title = preview.title,
                                        creator = preview.creator,
                                        platform = preview.platform,
                                        thumbnailUrl = preview.thumbnailUrl,
                                        durationSeconds = preview.durationSeconds,
                                        choice = selectedChoice,
                                        embedMetadata = embedMetadata,
                                        embedThumbnail = embedThumbnail,
                                        embedSubtitles = embedSubtitles,
                                        subtitleLang = preview.subtitleLanguages.firstOrNull()
                                            ?: settings.subtitleLanguage,
                                        autoCaptions = preview.hasAutoCaptions && preview.subtitleLanguages.isEmpty(),
                                        useAria2c = settings.useAria2c,
                                        filenameTemplate = settings.filenameTemplate,
                                    )
                                )
                            }
                        },
                        enabled = !preview.isPlaylist || selectedPlaylistIds.isNotEmpty(),
                        modifier = Modifier
                            .weight(0.58f)
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (preview.isPlaylist) {
                                "YOINK ${selectedPlaylistIds.size}"
                            } else {
                                "YOINK IT"
                            },
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }
    }
}
