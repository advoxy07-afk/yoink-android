package com.yoink.downloader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlaylistAdd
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.yoink.downloader.core.DownloadStatus
import com.yoink.downloader.core.Formatters
import com.yoink.downloader.core.MediaKind
import com.yoink.downloader.core.UrlUtils
import com.yoink.downloader.data.db.DownloadEntity
import com.yoink.downloader.designsystem.YoinkBadge
import com.yoink.downloader.designsystem.YoinkColors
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
    onOpenDownloads: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenEngineHealth: () -> Unit,
    onUpdateAndRetry: () -> Unit,
    engineHealth: EngineHealth,
    downloads: List<DownloadEntity>,
) {
    val clipboard = LocalClipboardManager.current
    val active = downloads.filter {
        it.parsedStatus == DownloadStatus.RUNNING ||
            it.parsedStatus == DownloadStatus.QUEUED ||
            it.parsedStatus == DownloadStatus.FETCHING
    }
    val recent = downloads.filter { it.parsedStatus == DownloadStatus.COMPLETED }.take(4)
    val detectedPlatform = if (UrlUtils.isValidMediaUrl(UrlUtils.normalizeUrl(urlInput))) {
        UrlUtils.detectPlatform(UrlUtils.normalizeUrl(urlInput))
    } else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Brand bar + live engine pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                YoinkWordmark()
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.clickable(onClick = onOpenEngineHealth),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = when {
                                engineHealth.updating -> MaterialTheme.colorScheme.primary
                                engineHealth.ytDlpReady -> YoinkColors.Success
                                else -> YoinkColors.Warning
                            },
                        )
                        Text(
                            text = when {
                                engineHealth.updating -> "Updating..."
                                engineHealth.ytDlpReady -> "Engine ready"
                                else -> "Starting..."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // Hero headline
        item {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    text = "What are we yoinking today?",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Drop a link. Choose your quality. You're done.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Smart clipboard banner (only when user has copied a supported link)
        if (!clipboardSuggestion.isNullOrBlank() && urlInput.isBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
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
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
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
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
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

        // Main URL input + quick controls
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = onUrlChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    placeholder = {
                        Text("Paste a YouTube, Instagram, or media link...")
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
                    Text(
                        text = "Detected: $detectedPlatform",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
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
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            if (showUpdateRetry) {
                                Text(
                                    text = "If this is a public video, yt-dlp may need an update or YouTube challenged your mobile IP.",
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

                // Video / Audio quick pills + Batch button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = quickMode == MediaKind.VIDEO,
                        onClick = { onQuickModeChange(MediaKind.VIDEO) },
                        label = { Text("Video") },
                        leadingIcon = {
                            Icon(Icons.Rounded.VideoLibrary, null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                    FilterChip(
                        selected = quickMode == MediaKind.AUDIO,
                        onClick = { onQuickModeChange(MediaKind.AUDIO) },
                        label = { Text("Audio") },
                        leadingIcon = {
                            Icon(Icons.Rounded.AudioFile, null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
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

                // Primary YOINK action button
                Button(
                    onClick = onYoinkClick,
                    enabled = !isFetching,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    if (isFetching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Inspecting link...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("YOINK", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        // Loading skeleton during metadata inspection
        if (isFetching) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                        Text(
                            text = "Fetching real formats, thumbnail, and playlist metadata...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Active download indicator
        if (active.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenDownloads),
                ) {
                    val top = active.first()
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
                                text = "${active.size} active download${if (active.size == 1) "" else "s"}",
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
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        YoinkProgressBar(progress = top.progress)
                    }
                }
            }
        }

        // Recent completed downloads
        if (recent.isNotEmpty()) {
            item {
                YoinkSectionHeader(
                    title = "Recent downloads",
                    trailing = {
                        Text(
                            text = "Library",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClick = onOpenLibrary),
                        )
                    },
                )
            }
            items(recent, key = { it.id }) { item ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenLibrary),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 72.dp, height = 46.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        ) {
                            if (!item.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = item.thumbnailUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            if (item.mediaKind == "AUDIO") Icons.Rounded.AudioFile else Icons.Rounded.VideoLibrary,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(3.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                YoinkBadge(item.formatLabel)
                                item.fileSizeBytes?.let {
                                    YoinkBadge(Formatters.formatBytes(it))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Honest usage footer
        item {
            Text(
                text = "Runs yt-dlp + FFmpeg directly on your device. No ads, no accounts, no cloud tracking. Only download media you have permission to save.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
            )
        }
    }
}
