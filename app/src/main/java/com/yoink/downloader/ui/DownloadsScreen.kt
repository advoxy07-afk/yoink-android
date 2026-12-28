package com.yoink.downloader.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoink.downloader.core.DownloadStatus
import com.yoink.downloader.core.Formatters
import com.yoink.downloader.data.db.DownloadEntity
import com.yoink.downloader.designsystem.YoinkArtwork
import com.yoink.downloader.designsystem.YoinkColors
import com.yoink.downloader.designsystem.YoinkPill
import com.yoink.downloader.designsystem.YoinkProgressBar
import com.yoink.downloader.designsystem.YoinkStateMessage
import com.yoink.downloader.storage.StorageHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsSheet(
    downloads: List<DownloadEntity>,
    onDismiss: () -> Unit,
    onPlayItem: (DownloadEntity) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClearCompleted: () -> Unit,
    onClearFailed: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        DownloadsContent(
            downloads = downloads,
            onPlayItem = { item ->
                onDismiss()
                onPlayItem(item)
            },
            onCancel = onCancel,
            onRetry = onRetry,
            onDelete = onDelete,
            onClearCompleted = onClearCompleted,
            onClearFailed = onClearFailed,
            bottomContentPadding = PaddingValues(bottom = 16.dp),
        )
    }
}

@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    customOutputDir: String = "",
    onPlayItem: (DownloadEntity) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClearCompleted: () -> Unit,
    onClearFailed: () -> Unit,
    onOpenBatch: () -> Unit = {},
    bottomContentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val totalUsedBytes = remember(downloads) {
        downloads.filter { it.parsedStatus == DownloadStatus.COMPLETED }
            .sumOf { it.fileSizeBytes ?: 0L }
    }
    val availableBytes = remember(customOutputDir, downloads.size) {
        StorageHelper.getAvailableBytes(customOutputDir)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Storage overview strip
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Yoink Storage · ${Formatters.formatBytes(totalUsedBytes)} used",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "${Formatters.formatBytes(availableBytes)} free on device · Downloads/YOINK",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onOpenBatch) {
                    Text("Batch")
                }
            }
        }
        DownloadsContent(
            downloads = downloads,
            onPlayItem = onPlayItem,
            onCancel = onCancel,
            onRetry = onRetry,
            onDelete = onDelete,
            onClearCompleted = onClearCompleted,
            onClearFailed = onClearFailed,
            bottomContentPadding = bottomContentPadding,
        )
    }
}

@Composable
private fun DownloadsContent(
    downloads: List<DownloadEntity>,
    onPlayItem: (DownloadEntity) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClearCompleted: () -> Unit,
    onClearFailed: () -> Unit,
    bottomContentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    val active = downloads.filter {
        it.parsedStatus == DownloadStatus.RUNNING || it.parsedStatus == DownloadStatus.FETCHING
    }
    val queued = downloads.filter { it.parsedStatus == DownloadStatus.QUEUED }
    val completed = downloads.filter { it.parsedStatus == DownloadStatus.COMPLETED }
    val failed = downloads.filter {
        it.parsedStatus == DownloadStatus.FAILED || it.parsedStatus == DownloadStatus.CANCELED
    }

    val currentList = when (selectedTab) {
        0 -> active
        1 -> queued
        2 -> completed
        else -> failed
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Downloads",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (selectedTab == 2 && completed.isNotEmpty()) {
                TextButton(onClick = onClearCompleted) { Text("Clear done") }
            } else if (selectedTab == 3 && failed.isNotEmpty()) {
                TextButton(onClick = onClearFailed) { Text("Clear all") }
            }
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            listOf(
                "Active (${active.size})",
                "Queue (${queued.size})",
                "Done (${completed.size})",
                "Failed (${failed.size})",
            ).forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    },
                )
            }
        }

        if (currentList.isEmpty()) {
            val (icon, title, subtitle) = when (selectedTab) {
                0 -> Triple(Icons.Rounded.Downloading, "Nothing running", "Live progress, speed, and ETA appear here.")
                1 -> Triple(Icons.Rounded.Downloading, "Queue is empty", "Add links or playlists and they'll line up cleanly.")
                2 -> Triple(Icons.Rounded.DownloadDone, "No completed downloads", "Saved files appear in your Library.")
                else -> Triple(Icons.Rounded.ErrorOutline, "All clean", "No failed or canceled downloads.")
            }
            YoinkStateMessage(icon = icon, title = title, subtitle = subtitle)
        } else {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 24.dp + bottomContentPadding.calculateBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(currentList, key = { it.id }) { item ->
                    DownloadRowCard(
                        entity = item,
                        onPlay = { onPlayItem(item) },
                        onCancel = { onCancel(item.id) },
                        onRetry = { onRetry(item.id) },
                        onDelete = { onDelete(item.id) },
                        onShare = {
                            item.filePath?.let { path ->
                                StorageHelper.createShareFileIntent(context, path)?.let {
                                    runCatching { context.startActivity(Intent.createChooser(it, "Share media")) }
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadRowCard(
    entity: DownloadEntity,
    onPlay: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
) {
    val status = entity.parsedStatus
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = status == DownloadStatus.COMPLETED, onClick = onPlay),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                YoinkArtwork(
                    url = entity.thumbnailUrl,
                    contentDescription = entity.title,
                    isAudio = entity.mediaKind == "AUDIO",
                    modifier = Modifier.size(width = 68.dp, height = 44.dp),
                    cornerRadius = 10.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entity.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        YoinkPill(entity.formatLabel)
                        val size = entity.fileSizeBytes ?: entity.estimatedBytes
                        if (size != null && size > 0) {
                            YoinkPill(Formatters.formatBytes(size))
                        }
                    }
                }
            }

            if (status == DownloadStatus.RUNNING || status == DownloadStatus.FETCHING) {
                YoinkProgressBar(progress = entity.progress)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = entity.statusLine.ifBlank { "Downloading..." },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${(entity.progress * 100).toInt()}% · ETA ${Formatters.formatEta(entity.etaSeconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (status == DownloadStatus.FAILED && !entity.errorMessage.isNullOrBlank()) {
                Text(
                    text = entity.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = YoinkColors.Danger,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (status) {
                    DownloadStatus.RUNNING, DownloadStatus.FETCHING, DownloadStatus.QUEUED -> {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Cancel, contentDescription = "Cancel", tint = YoinkColors.Danger)
                        }
                    }
                    DownloadStatus.COMPLETED -> {
                        if (!entity.filePath.isNullOrBlank()) {
                            IconButton(onClick = onPlay) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play in YOINK", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = onShare) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share file")
                            }
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete entry", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELED -> {
                        val clipboard = LocalClipboardManager.current
                        if (!entity.errorMessage.isNullOrBlank()) {
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(entity.errorMessage))
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy error",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(onClick = onRetry) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
