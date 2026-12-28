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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.yoink.downloader.designsystem.YoinkMusicSquareCard
import com.yoink.downloader.designsystem.YoinkSectionHeader
import com.yoink.downloader.designsystem.YoinkShimmerBox
import com.yoink.downloader.designsystem.YoinkVideoFeedRow
import com.yoink.downloader.designsystem.YoinkVideoShelfCard
import com.yoink.downloader.designsystem.YoinkWordmark
import com.yoink.downloader.downloader.EngineHealth
import com.yoink.downloader.innertube.YouTubeInnerTubeService
import com.yoink.downloader.innertube.YouTubeMusicService
import com.yoink.downloader.innertube.YtMusicItem
import com.yoink.downloader.innertube.YtMusicItemType
import com.yoink.downloader.innertube.YtMusicShelf
import com.yoink.downloader.innertube.YtVideo
import kotlinx.coroutines.launch

@Composable
fun HomeFeedScreen(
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
    onOpenSettings: () -> Unit,
    onOpenDownloadsTab: () -> Unit,
    onOpenMusicTab: () -> Unit,
    onOpenLibraryTab: () -> Unit,
    onPlayLocalMedia: (DownloadEntity, List<DownloadEntity>) -> Unit,
    onPlayOnlineVideo: (YtVideo) -> Unit,
    onDownloadUrl: (String) -> Unit,
    onPlayMusicItem: (YtMusicItem, List<YtMusicItem>) -> Unit,
    onOpenMusicCollection: (YtMusicItem) -> Unit,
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
    val scope = rememberCoroutineScope()

    var feedVideos by remember { mutableStateOf<List<YtVideo>>(emptyList()) }
    var musicShelves by remember { mutableStateOf<List<YtMusicShelf>>(emptyList()) }
    var isLoadingFeed by remember { mutableStateOf(true) }
    var feedError by remember { mutableStateOf<String?>(null) }

    fun loadFeeds() {
        isLoadingFeed = true
        feedError = null
        scope.launch {
            val vRes = YouTubeInnerTubeService.getHomeFeed()
            val mRes = YouTubeMusicService.getHomeShelves()
            feedVideos = vRes.getOrDefault(emptyList())
            musicShelves = mRes.getOrDefault(emptyList())
            if (feedVideos.isEmpty() && musicShelves.isEmpty()) {
                feedError = vRes.exceptionOrNull()?.localizedMessage ?: "Offline or unable to reach YouTube."
            }
            isLoadingFeed = false
        }
    }

    LaunchedEffect(Unit) { loadFeeds() }

    val completed = remember(downloads) { downloads.filter { it.parsedStatus == DownloadStatus.COMPLETED } }
    val continueWatching = recentlyPlayed.filter { it.mediaKind == "VIDEO" }.take(8)
    val continueListening = recentlyPlayed.filter { it.mediaKind == "AUDIO" }.take(8)
    val detectedPlatform = if (UrlUtils.isValidMediaUrl(UrlUtils.normalizeUrl(urlInput))) {
        UrlUtils.detectPlatform(UrlUtils.normalizeUrl(urlInput))
    } else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 24.dp + bottomContentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Minimal Apple x YouTube iOS top header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                YoinkWordmark()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(onClick = onOpenBatch) {
                        Icon(
                            imageVector = Icons.Rounded.PlaylistAdd,
                            contentDescription = "Batch download",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Clipboard detection banner
        if (!clipboardSuggestion.isNullOrBlank() && urlInput.isBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAcceptClipboard(clipboardSuggestion) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Link detected · ${UrlUtils.detectPlatform(clipboardSuggestion)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = clipboardSuggestion,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = onDismissClipboard, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Compact sleek Yoink URL bar (preserves instant downloading right from Home!)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = onUrlChange,
                        placeholder = {
                            Text(
                                text = "Paste link to download...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = if (detectedPlatform != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        trailingIcon = {
                            if (urlInput.isNotBlank()) {
                                IconButton(onClick = { onUrlChange("") }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        val pasted = clipboard.getText()?.text
                                        val first = UrlUtils.extractFirstUrl(pasted)
                                        if (!first.isNullOrBlank()) {
                                            onUrlChange(first)
                                        }
                                    },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", modifier = Modifier.size(17.dp))
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { if (urlInput.isNotBlank()) onYoinkClick() }),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = onYoinkClick,
                        enabled = urlInput.isNotBlank() && !isFetching,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        if (isFetching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Yoink", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (!errorMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        if (engineHealth.ytDlpReady) {
                            TextButton(onClick = onUpdateAndRetry) { Text("Update yt-dlp") }
                        }
                    }
                }
            }
        }

        // Continue Watching (offline local videos)
        if (continueWatching.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    YoinkSectionHeader(title = "Continue Watching")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(continueWatching, key = { "cw_${it.id}" }) { entity ->
                            val frac = if (entity.durationSeconds > 0) {
                                (entity.lastPositionMs / (entity.durationSeconds * 1000f)).coerceIn(0f, 1f)
                            } else null
                            YoinkVideoShelfCard(
                                title = entity.title,
                                subtitle = entity.creator,
                                thumbnailUrl = entity.thumbnailUrl,
                                durationSeconds = entity.durationSeconds,
                                progressFraction = frac,
                                onClick = { onPlayLocalMedia(entity, continueWatching) },
                            )
                        }
                    }
                }
            }
        }

        // Recently Played Music (offline)
        if (continueListening.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    YoinkSectionHeader(
                        title = "Recently Played",
                        trailing = {
                            TextButton(onClick = onOpenMusicTab) { Text("Music") }
                        },
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(continueListening, key = { "cl_${it.id}" }) { entity ->
                            YoinkMusicSquareCard(
                                title = entity.title,
                                subtitle = entity.creator,
                                artworkUrl = entity.thumbnailUrl,
                                onClick = { onPlayLocalMedia(entity, continueListening) },
                                size = 136.dp,
                            )
                        }
                    }
                }
            }
        }

        // Music For You (live YouTube Music shelf)
        val firstMusicShelf = musicShelves.firstOrNull()
        if (firstMusicShelf != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    YoinkSectionHeader(
                        title = firstMusicShelf.title.ifBlank { "Music For You" },
                        trailing = {
                            TextButton(onClick = onOpenMusicTab) { Text("See all") }
                        },
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(firstMusicShelf.items.take(12), key = { "hm_${it.type}_${it.id}" }) { musicItem ->
                            YoinkMusicSquareCard(
                                title = musicItem.title,
                                subtitle = musicItem.artistName.ifBlank { musicItem.subtitle },
                                artworkUrl = musicItem.artworkUrl,
                                isArtist = musicItem.type == YtMusicItemType.ARTIST,
                                onClick = {
                                    if (musicItem.type == YtMusicItemType.SONG || musicItem.type == YtMusicItemType.VIDEO) {
                                        onPlayMusicItem(musicItem, firstMusicShelf.items.filter { it.type == YtMusicItemType.SONG || it.type == YtMusicItemType.VIDEO })
                                    } else {
                                        onOpenMusicCollection(musicItem)
                                    }
                                },
                                size = 142.dp,
                            )
                        }
                    }
                }
            }
        }

        // Your Playlists
        if (playlists.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    YoinkSectionHeader(
                        title = "Your Playlists",
                        trailing = {
                            TextButton(onClick = onOpenLibraryTab) { Text("Library") }
                        },
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(playlists.take(8), key = { "pl_${it.id}" }) { pl ->
                            val count = playlistItems.count { it.playlistId == pl.id }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .width(156.dp)
                                    .clickable { onOpenPlaylist(pl) },
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "$count track${if (count == 1) "" else "s"}",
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

        // Recent Downloads shelf
        if (completed.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    YoinkSectionHeader(
                        title = "Downloads",
                        trailing = {
                            TextButton(onClick = onOpenDownloadsTab) { Text("Manage") }
                        },
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(completed.take(8), key = { "dl_${it.id}" }) { entity ->
                            YoinkVideoShelfCard(
                                title = entity.title,
                                subtitle = "${entity.creator} · ${Formatters.formatBytes(entity.fileSizeBytes ?: 0L)}",
                                thumbnailUrl = entity.thumbnailUrl,
                                durationSeconds = entity.durationSeconds,
                                badge = if (entity.mediaKind == "AUDIO") entity.container else null,
                                onClick = { onPlayLocalMedia(entity, completed) },
                                width = 200.dp,
                            )
                        }
                    }
                }
            }
        }

        // Recommended & Trending YouTube Videos header
        item {
            YoinkSectionHeader(
                title = "Recommended & Trending",
                trailing = {
                    IconButton(onClick = { loadFeeds() }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh feed",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
            )
        }

        if (isLoadingFeed && feedVideos.isEmpty()) {
            items(3) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    YoinkShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(195.dp),
                        cornerRadius = 16.dp,
                    )
                    YoinkShimmerBox(modifier = Modifier.fillMaxWidth(0.8f).height(16.dp), cornerRadius = 6.dp)
                    YoinkShimmerBox(modifier = Modifier.fillMaxWidth(0.5f).height(12.dp), cornerRadius = 6.dp)
                }
            }
        } else if (feedVideos.isEmpty() && !feedError.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "YouTube feed unavailable right now",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = feedError.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { loadFeeds() }) { Text("Try again") }
                    }
                }
            }
        } else {
            items(feedVideos.take(20), key = { "yt_${it.id}" }) { video ->
                YoinkVideoFeedRow(
                    title = video.title,
                    channel = video.channelName,
                    metaLine = listOf(video.viewCountText, video.publishedText).filter { it.isNotBlank() }.joinToString(" · "),
                    thumbnailUrl = video.thumbnailUrl,
                    channelAvatarUrl = video.channelAvatarUrl,
                    durationSeconds = video.durationSeconds,
                    badge = if (video.isLive) "LIVE" else if (video.isShort) "SHORT" else null,
                    onClick = { onPlayOnlineVideo(video) },
                    onDownloadClick = { onDownloadUrl(video.watchUrl) },
                )
            }
        }
    }
}
