package com.yoink.downloader.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoink.downloader.core.DownloadStatus
import com.yoink.downloader.core.Formatters
import com.yoink.downloader.data.db.DownloadEntity
import com.yoink.downloader.data.db.PlaylistEntity
import com.yoink.downloader.data.db.PlaylistItemEntity
import com.yoink.downloader.designsystem.YoinkArtwork
import com.yoink.downloader.designsystem.YoinkColors
import com.yoink.downloader.designsystem.YoinkPill
import com.yoink.downloader.designsystem.YoinkStateMessage
import com.yoink.downloader.storage.StorageHelper

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    MUSIC("Music"),
    REELS("Reels"),
    PLAYLISTS("Playlists"),
    FAVORITES("Favorites"),
    RECENT("Recent"),
}

private enum class LibrarySort(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    TITLE("Title A-Z"),
    SIZE("Largest"),
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    downloads: List<DownloadEntity>,
    recentlyPlayed: List<DownloadEntity>,
    playlists: List<PlaylistEntity>,
    playlistItems: List<PlaylistItemEntity>,
    onPlayItem: (DownloadEntity, List<DownloadEntity>) -> Unit,
    onPlayNext: (DownloadEntity) -> Unit,
    onAddToQueue: (DownloadEntity) -> Unit,
    onToggleFavorite: (String, Boolean) -> Unit,
    onRenameItem: (String, String) -> Unit,
    onDeleteItem: (String) -> Unit,
    onDeleteMany: (List<String>) -> Unit,
    onRequestAddToPlaylist: (List<String>) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    bottomContentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var sort by remember { mutableStateOf(LibrarySort.NEWEST) }
    var isGrid by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DownloadEntity?>(null) }
    var detailsTarget by remember { mutableStateOf<DownloadEntity?>(null) }
    val selectedIds = remember { mutableStateListOf<String>() }
    val selectionMode = selectedIds.isNotEmpty()

    val completed = remember(downloads) {
        downloads.filter { it.parsedStatus == DownloadStatus.COMPLETED }
    }

    val filtered = remember(completed, recentlyPlayed, query, filter, sort) {
        val base = when (filter) {
            LibraryFilter.ALL -> completed
            LibraryFilter.VIDEOS -> completed.filter { it.mediaKind == "VIDEO" && !it.isReelOrShort }
            LibraryFilter.MUSIC -> completed.filter { it.mediaKind == "AUDIO" }
            LibraryFilter.REELS -> completed.filter { it.isReelOrShort }
            LibraryFilter.FAVORITES -> completed.filter { it.isFavorite }
            LibraryFilter.RECENT -> recentlyPlayed
            LibraryFilter.PLAYLISTS -> emptyList()
        }
        val searched = base.filter { item ->
            val q = query.trim().lowercase()
            q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.creator.lowercase().contains(q) ||
                item.platform.lowercase().contains(q)
        }
        if (filter == LibraryFilter.RECENT) {
            searched
        } else {
            when (sort) {
                LibrarySort.NEWEST -> searched.sortedByDescending { it.createdAt }
                LibrarySort.OLDEST -> searched.sortedBy { it.createdAt }
                LibrarySort.TITLE -> searched.sortedBy { it.title.lowercase() }
                LibrarySort.SIZE -> searched.sortedByDescending { it.fileSizeBytes ?: 0L }
            }
        }
    }

    fun toggleSelect(id: String) {
        if (selectedIds.contains(id)) selectedIds.remove(id) else selectedIds.add(id)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header or selection bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (selectionMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = { selectedIds.clear() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                    }
                    Text(
                        text = "${selectedIds.size} selected",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Row {
                    IconButton(onClick = {
                        onRequestAddToPlaylist(selectedIds.toList())
                        selectedIds.clear()
                    }) {
                        Icon(Icons.Rounded.PlaylistAdd, contentDescription = "Add selected to playlist")
                    }
                    IconButton(onClick = {
                        onDeleteMany(selectedIds.toList())
                        selectedIds.clear()
                    }) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete selected",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            } else {
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (filter == LibraryFilter.PLAYLISTS) {
                        TextButton(onClick = { showCreatePlaylist = true }) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New")
                        }
                    } else {
                        Box {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.Rounded.Sort, contentDescription = "Sort")
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                            ) {
                                LibrarySort.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.label,
                                                color = if (sort == option) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                        },
                                        onClick = {
                                            sort = option
                                            showSortMenu = false
                                        },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { isGrid = !isGrid }) {
                            Icon(
                                imageVector = if (isGrid) Icons.Rounded.ViewList else Icons.Rounded.GridView,
                                contentDescription = if (isGrid) "List view" else "Grid view",
                            )
                        }
                    }
                }
            }
        }

        // Search input (hidden on playlists tab)
        if (filter != LibraryFilter.PLAYLISTS) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                placeholder = { Text("Search titles, creators, platforms...") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
        }

        // Horizontal filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibraryFilter.entries.forEach { tab ->
                FilterChip(
                    selected = filter == tab,
                    onClick = {
                        filter = tab
                        selectedIds.clear()
                    },
                    label = { Text(tab.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                )
            }
        }

        if (filter == LibraryFilter.PLAYLISTS) {
            if (playlists.isEmpty()) {
                YoinkStateMessage(
                    icon = Icons.Rounded.QueueMusic,
                    title = "No playlists yet",
                    subtitle = "Group your offline tracks and videos into custom playlists.",
                    action = {
                        TextButton(onClick = { showCreatePlaylist = true }) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Create playlist")
                        }
                    },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 20.dp + bottomContentPadding.calculateBottomPadding(),
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        val itemsForPl = playlistItems.filter { it.playlistId == playlist.id }
                        val firstThumb = itemsForPl.firstNotNullOfOrNull { link ->
                            completed.find { it.id == link.downloadId }?.thumbnailUrl
                        } ?: playlist.coverArtworkUrl
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onOpenPlaylist(playlist) },
                                    onLongClick = { onOpenPlaylist(playlist) },
                                ),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                YoinkArtwork(
                                    url = firstThumb,
                                    contentDescription = playlist.name,
                                    isAudio = true,
                                    modifier = Modifier.size(56.dp),
                                    cornerRadius = 12.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${itemsForPl.size} item${if (itemsForPl.size == 1) "" else "s"}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete playlist",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else if (filtered.isEmpty()) {
            YoinkStateMessage(
                icon = Icons.Rounded.FolderOpen,
                title = "Nothing here yet",
                subtitle = when (filter) {
                    LibraryFilter.FAVORITES -> "Mark tracks or videos as favorites to pin them here."
                    LibraryFilter.RECENT -> "Play media inside YOINK to build your recently played history."
                    else -> "Completed videos and music saved on your device appear here."
                },
            )
        } else if (isGrid) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 20.dp + bottomContentPadding.calculateBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filtered, key = { it.id }) { item ->
                    val isSelected = selectedIds.contains(item.id)
                    LibraryGridCard(
                        item = item,
                        isSelected = isSelected,
                        onClick = {
                            if (selectionMode) toggleSelect(item.id) else onPlayItem(item, filtered)
                        },
                        onLongClick = { toggleSelect(item.id) },
                        onPlayNext = { onPlayNext(item) },
                        onAddToQueue = { onAddToQueue(item) },
                        onAddToPlaylist = { onRequestAddToPlaylist(listOf(item.id)) },
                        onToggleFavorite = { onToggleFavorite(item.id, !item.isFavorite) },
                        onRename = { renameTarget = item },
                        onShare = {
                            item.filePath?.let { p ->
                                StorageHelper.createShareFileIntent(context, p)?.let {
                                    runCatching { context.startActivity(Intent.createChooser(it, "Share")) }
                                }
                            }
                        },
                        onDetails = { detailsTarget = item },
                        onDelete = { onDeleteItem(item.id) },
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 20.dp + bottomContentPadding.calculateBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.id }) { item ->
                    val isSelected = selectedIds.contains(item.id)
                    LibraryListCard(
                        item = item,
                        isSelected = isSelected,
                        onClick = {
                            if (selectionMode) toggleSelect(item.id) else onPlayItem(item, filtered)
                        },
                        onLongClick = { toggleSelect(item.id) },
                        onPlayNext = { onPlayNext(item) },
                        onAddToQueue = { onAddToQueue(item) },
                        onAddToPlaylist = { onRequestAddToPlaylist(listOf(item.id)) },
                        onToggleFavorite = { onToggleFavorite(item.id, !item.isFavorite) },
                        onRename = { renameTarget = item },
                        onShare = {
                            item.filePath?.let { p ->
                                StorageHelper.createShareFileIntent(context, p)?.let {
                                    runCatching { context.startActivity(Intent.createChooser(it, "Share")) }
                                }
                            }
                        },
                        onDetails = { detailsTarget = item },
                        onDelete = { onDeleteItem(item.id) },
                    )
                }
            }
        }
    }

    if (showCreatePlaylist) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylist = false },
            onConfirm = { name ->
                showCreatePlaylist = false
                onCreatePlaylist(name)
            },
        )
    }

    renameTarget?.let { target ->
        RenameMediaDialog(
            initialTitle = target.title,
            onDismiss = { renameTarget = null },
            onConfirm = { newTitle ->
                renameTarget = null
                onRenameItem(target.id, newTitle)
            },
        )
    }

    detailsTarget?.let { target ->
        FileDetailsDialog(
            item = target,
            onDismiss = { detailsTarget = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryListCard(
    item: DownloadEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onDetails: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(15.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                YoinkArtwork(
                    url = item.thumbnailUrl,
                    contentDescription = item.title,
                    isAudio = item.mediaKind == "AUDIO",
                    modifier = Modifier.size(width = 68.dp, height = 46.dp),
                    cornerRadius = 10.dp,
                )
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .size(width = 68.dp, height = 46.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(YoinkColors.BgDark.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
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
                Spacer(Modifier.height(3.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    YoinkPill(item.formatLabel)
                    if (item.durationSeconds > 0) {
                        YoinkPill(Formatters.formatDuration(item.durationSeconds))
                    }
                    item.fileSizeBytes?.let { YoinkPill(Formatters.formatBytes(it)) }
                }
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (item.isFavorite) YoinkColors.Danger else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                MediaItemMenu(
                    expanded = menuExpanded,
                    isFavorite = item.isFavorite,
                    onDismiss = { menuExpanded = false },
                    onPlay = onClick,
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onAddToPlaylist = onAddToPlaylist,
                    onToggleFavorite = onToggleFavorite,
                    onRename = onRename,
                    onShare = onShare,
                    onDetails = onDetails,
                    onDelete = onDelete,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryGridCard(
    item: DownloadEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onDetails: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                YoinkArtwork(
                    url = item.thumbnailUrl,
                    contentDescription = item.title,
                    isAudio = item.mediaKind == "AUDIO",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (item.mediaKind == "AUDIO") 1f else 16f / 10f),
                    cornerRadius = 12.dp,
                )
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else if (item.durationSeconds > 0) {
                    Surface(
                        color = YoinkColors.BgDark.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = Formatters.formatDuration(item.durationSeconds),
                            style = MaterialTheme.typography.labelSmall,
                            color = YoinkColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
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
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "Options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    MediaItemMenu(
                        expanded = menuExpanded,
                        isFavorite = item.isFavorite,
                        onDismiss = { menuExpanded = false },
                        onPlay = onClick,
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onAddToPlaylist = onAddToPlaylist,
                        onToggleFavorite = onToggleFavorite,
                        onRename = onRename,
                        onShare = onShare,
                        onDetails = onDetails,
                        onDelete = onDelete,
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaItemMenu(
    expanded: Boolean,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onDetails: () -> Unit,
    onDelete: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("Play") },
            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
            onClick = { onDismiss(); onPlay() },
        )
        DropdownMenuItem(
            text = { Text("Play next") },
            leadingIcon = { Icon(Icons.Rounded.QueuePlayNext, null) },
            onClick = { onDismiss(); onPlayNext() },
        )
        DropdownMenuItem(
            text = { Text("Add to queue") },
            leadingIcon = { Icon(Icons.Rounded.QueueMusic, null) },
            onClick = { onDismiss(); onAddToQueue() },
        )
        DropdownMenuItem(
            text = { Text("Add to playlist") },
            leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null) },
            onClick = { onDismiss(); onAddToPlaylist() },
        )
        DropdownMenuItem(
            text = { Text(if (isFavorite) "Remove favorite" else "Favorite") },
            leadingIcon = { Icon(if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null) },
            onClick = { onDismiss(); onToggleFavorite() },
        )
        DropdownMenuItem(
            text = { Text("Rename") },
            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
            onClick = { onDismiss(); onRename() },
        )
        DropdownMenuItem(
            text = { Text("Share") },
            leadingIcon = { Icon(Icons.Rounded.Share, null) },
            onClick = { onDismiss(); onShare() },
        )
        DropdownMenuItem(
            text = { Text("File details") },
            leadingIcon = { Icon(Icons.Rounded.Info, null) },
            onClick = { onDismiss(); onDetails() },
        )
        DropdownMenuItem(
            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
            onClick = { onDismiss(); onDelete() },
        )
    }
}
