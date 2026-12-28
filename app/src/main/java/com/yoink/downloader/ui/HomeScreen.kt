package com.yoink.downloader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoink.downloader.core.DownloadStatus
import com.yoink.downloader.core.Formatters
import com.yoink.downloader.core.MediaKind
import com.yoink.downloader.core.UrlUtils
import com.yoink.downloader.data.db.DownloadEntity
import com.yoink.downloader.data.db.PlaylistEntity
import com.yoink.downloader.data.db.PlaylistItemEntity
import com.yoink.downloader.designsystem.YoinkArtwork
import com.yoink.downloader.designsystem.YoinkPill
import com.yoink.downloader.designsystem.YoinkProgressBar
import com.yoink.downloader.designsystem.YoinkSectionHeader
import com.yoink.downloader.designsystem.YoinkWordmark
import com.yoink.downloader.downloader.EngineHealth

@Composable
fun HomeScreen(
    urlInput: String,
    onUrlChange: (String) -> Unit,
    quickMode: MediaKind,
    onQuickModeChange: (MediaKind) -> Unit,
    isFetching: Boolean,
    errorMessage: String?,
    clipboardSuggestion: String?,
    onAcceptClipboard: (String) -> Unit,
    onDismissClipboard: () -> Unit,
    onYoinkClick: () -> Unit,
    onOpenBatch: () -> Unit,
    onOpenDownloadsSheet: () -> Unit,
    onOpenLibrary: () -> Unit,
    onPlayMedia: (DownloadEntity, List<DownloadEntity>) -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    onUpdateAndRetry: () -> Unit,
    engineHealth: EngineHealth,
    downloads: List<DownloadEntity>,
    recentlyPlayed: List<DownloadEntity>,
    playlists: List<PlaylistEntity>,
    playlistItems: List<PlaylistItemEntity>,
    bottomContentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val clipboard = LocalClipboardManager.current
    val active = downloads.filter {
        it.parsedStatus == DownloadStatus.RUNNING ||
            it.parsedStatus == DownloadStatus.QUEUED ||
            it.parsedStatus == DownloadStatus.FETCHING
    }
    val completed = downloads.filter { it.parsedStatus == DownloadStatus.COMPLETED }
    val recentDownloaded = completed.take(6)
    val continueListening = recentlyPlayed.filter { it.mediaKind == "AUDIO" }.take(6)
    val continueWatching = recentlyPlayed.filter { it.mediaKind == "VIDEO" }.take(6)
    val detectedPlatform = if (UrlUtils.isValidMediaUrl(UrlUtils.normalizeUrl(urlInput))) {
        UrlUtils.detectPlatform(UrlUtils.normalizeUrl(urlInput))
    } else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 16.dp,
            bottom = 24.dp + bottomContentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Minimal top brand bar with live Downloads pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                YoinkWordmark()
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (active.isNotEmpty()) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (active.isNotEmpty()) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                    ),
                    modifier = Modifier.clickable(onClick = onOpenDownloadsSheet),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Downloading,
                            contentDescription = "Downloads",
                            modifier = Modifier.size(15.dp),
                            tint = if (active.isNotEmpty()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Text(
                            text = if (active.isNotEmpty()) "${active.size} active" else "Queue",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (active.isNotEmpty()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }

        // Editorial greeting
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Download anything. Play it right here.",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Fast on-device yt-dlp downloads with a built-in ReChord-inspired player.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Smart clipboard detection banner
        if (!clipboardSuggestion.isNullOrBlank() && urlInput.isBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAcceptClipboard(clipboardSuggestion) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Rounded.ContentPaste,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Copied ${UrlUtils.detectPlatform(clipboardSuggestion)} link",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = clipboardSuggestion,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onDismissClipboard, modifier = Modifier.size(28.dp)) {
                            Icon(
                                Icons.Rounded.Clear,
                                contentDescription = "Dismiss",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // Paste-link input card
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = onUrlChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    placeholder = {
                        Text(
                            "Paste a YouTube or Instagram link...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Link,
                            contentDescription = null,
                            tint = if (detectedPlatform != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    },
                    trailingIcon = {
                        if (urlInput.isNotEmpty()) {
                            IconButton(onClick = { onUrlChange("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear URL")
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val pasted = clipboard.getText()?.text
                                    val found = UrlUtils.extractFirstUrl(pasted) ?: pasted?.trim()
                                    if (!found.isNullOrBlank()) onUrlChange(found)
                                }
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste URL")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onYoinkClick() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                )

                if (detectedPlatform != null) {
                    YoinkPill(
                        text = detectedPlatform,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                    )
                }

                if (!errorMessage.isNullOrBlank()) {
                    val lowerErr = errorMessage.lowercase()
                    val showUpdateRetry = lowerErr.contains("sign in") ||
                        lowerErr.contains("bot") ||
                        lowerErr.contains("400") ||
                        lowerErr.contains("403") ||
                        lowerErr.contains("signature")
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            if (showUpdateRetry) {
                                Text(
                                    text = "Updating yt-dlp often resolves YouTube verification errors on public links.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedButton(
                                    onClick = onUpdateAndRetry,
                                    enabled = !engineHealth.updating && !isFetching,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        if (engineHealth.updating) "Updating yt-dlp..." else "Update yt-dlp & retry",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = quickMode == MediaKind.VIDEO,
                        onClick = { onQuickModeChange(MediaKind.VIDEO) },
                        label = { Text("Video") },
                        leadingIcon = { Icon(Icons.Rounded.VideoLibrary, null, Modifier.size(16.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                    FilterChip(
                        selected = quickMode == MediaKind.AUDIO,
                        onClick = { onQuickModeChange(MediaKind.AUDIO) },
                        label = { Text("Audio") },
                        leadingIcon = { Icon(Icons.Rounded.AudioFile, null, Modifier.size(16.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = onOpenBatch,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.PlaylistAdd, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Batch", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Button(
                    onClick = onYoinkClick,
                    enabled = !isFetching,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    if (isFetching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Fetching formats...", fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(Icons.Rounded.ArrowDownward, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Inspect Link", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (isFetching) {
            item {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        }

        // Live active downloads banner (opens DownloadsSheet)
        if (active.isNotEmpty()) {
            item {
                val top = active.first()
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenDownloadsSheet),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${active.size} downloading",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "${(top.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = top.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        YoinkProgressBar(progress = top.progress)
                    }
                }
            }
        }

        // Continue listening
        if (continueListening.isNotEmpty()) {
            item { YoinkSectionHeader("Continue listening") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(continueListening, key = { it.id }) { item ->
                        MediaRailCard(
                            item = item,
                            isSquare = true,
                            onClick = { onPlayMedia(item, continueListening) },
                        )
                    }
                }
            }
        }

        // Continue watching
        if (continueWatching.isNotEmpty()) {
            item { YoinkSectionHeader("Continue watching") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(continueWatching, key = { it.id }) { item ->
                        MediaRailCard(
                            item = item,
                            isSquare = false,
                            onClick = { onPlayMedia(item, continueWatching) },
                        )
                    }
                }
            }
        }

        // Recently downloaded
        if (recentDownloaded.isNotEmpty()) {
            item {
                YoinkSectionHeader(
                    title = "Recently downloaded",
                    trailing = {
                        Text(
                            text = "See all",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClick = onOpenLibrary),
                        )
                    },
                )
            }
            items(recentDownloaded.take(4), key = { it.id }) { item ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayMedia(item, completed) },
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        YoinkArtwork(
                            url = item.thumbnailUrl,
                            contentDescription = item.title,
                            isAudio = item.mediaKind == "AUDIO",
                            modifier = Modifier.size(width = 64.dp, height = 44.dp),
                            cornerRadius = 10.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = buildString {
                                    append(item.creator)
                                    append(" · ")
                                    append(item.formatLabel)
                                    item.fileSizeBytes?.let { append(" · ${Formatters.formatBytes(it)}") }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Recently added playlists
        if (playlists.isNotEmpty()) {
            item { YoinkSectionHeader("Playlists") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(playlists.take(6), key = { it.id }) { playlist ->
                        val itemsForPl = playlistItems.filter { it.playlistId == playlist.id }
                        val firstThumb = itemsForPl.firstNotNullOfOrNull { link ->
                            completed.find { it.id == link.downloadId }?.thumbnailUrl
                        } ?: playlist.coverArtworkUrl
                        Column(
                            modifier = Modifier
                                .width(132.dp)
                                .clickable { onOpenPlaylist(playlist) },
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            YoinkArtwork(
                                url = firstThumb,
                                contentDescription = playlist.name,
                                isAudio = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f),
                                cornerRadius = 14.dp,
                            )
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${itemsForPl.size} item${if (itemsForPl.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaRailCard(
    item: DownloadEntity,
    isSquare: Boolean,
    onClick: () -> Unit,
) {
    val cardWidth = if (isSquare) 136.dp else 196.dp
    val ratio = if (isSquare) 1f else 16f / 9f
    Column(
        modifier = Modifier
            .width(cardWidth)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        YoinkArtwork(
            url = item.thumbnailUrl,
            contentDescription = item.title,
            isAudio = item.mediaKind == "AUDIO",
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio),
            cornerRadius = 14.dp,
        )
        if (!isSquare && item.durationSeconds > 0 && item.lastPositionMs > 0L) {
            val frac = (item.lastPositionMs.toFloat() / (item.durationSeconds * 1000f)).coerceIn(0f, 1f)
            YoinkProgressBar(progress = frac, height = 2.5.dp)
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = item.creator,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
