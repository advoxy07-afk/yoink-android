package com.yoink.downloader.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoink.downloader.data.db.DownloadEntity
import com.yoink.downloader.designsystem.YoinkArtwork
import com.yoink.downloader.designsystem.YoinkMusicSquareCard
import com.yoink.downloader.designsystem.YoinkSectionHeader
import com.yoink.downloader.designsystem.YoinkShimmerBox
import com.yoink.downloader.designsystem.YoinkStateMessage
import com.yoink.downloader.designsystem.YoinkTrackRow
import com.yoink.downloader.innertube.YouTubeMusicService
import com.yoink.downloader.innertube.YtMusicCollectionDetail
import com.yoink.downloader.innertube.YtMusicItem
import com.yoink.downloader.innertube.YtMusicItemType
import com.yoink.downloader.innertube.YtMusicShelf
import kotlinx.coroutines.launch

@Composable
fun MusicHomeScreen(
    localMusic: List<DownloadEntity>,
    currentMediaId: String?,
    onPlayLocalMusic: (DownloadEntity, List<DownloadEntity>) -> Unit,
    onPlayMusicItem: (YtMusicItem, List<YtMusicItem>) -> Unit,
    onOpenCollection: (YtMusicItem) -> Unit,
    onDownloadUrl: (String) -> Unit,
    onOpenEqualizer: () -> Unit,
    bottomContentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val scope = rememberCoroutineScope()
    var homeShelves by remember { mutableStateOf<List<YtMusicShelf>>(emptyList()) }
    var exploreShelves by remember { mutableStateOf<List<YtMusicShelf>>(emptyList()) }
    var chartShelves by remember { mutableStateOf<List<YtMusicShelf>>(emptyList()) }
    var moods by remember { mutableStateOf<List<YtMusicItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun loadAll() {
        loading = true
        errorMsg = null
        scope.launch {
            val h = YouTubeMusicService.getHomeShelves()
            val e = YouTubeMusicService.getExploreShelves()
            val c = YouTubeMusicService.getChartsShelves()
            val m = YouTubeMusicService.getMoodsAndGenres()
            homeShelves = h.getOrDefault(emptyList())
            exploreShelves = e.getOrDefault(emptyList())
            chartShelves = c.getOrDefault(emptyList())
            moods = m.getOrDefault(emptyList())
            if (homeShelves.isEmpty() && exploreShelves.isEmpty()) {
                errorMsg = h.exceptionOrNull()?.localizedMessage ?: "Unable to connect to YouTube Music."
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) { loadAll() }

    val allShelves = remember(homeShelves, exploreShelves, chartShelves) {
        (homeShelves + exploreShelves + chartShelves).distinctBy { it.title }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 24.dp + bottomContentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Apple Music-inspired header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Music",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Stream YouTube Music or play offline",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row {
                    IconButton(onClick = onOpenEqualizer) {
                        Icon(Icons.Rounded.Equalizer, contentDescription = "Equalizer", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { loadAll() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Offline Library quick shelf (zero network needed)
        if (localMusic.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    YoinkSectionHeader(
                        title = "On Your Device",
                        trailing = {
                            TextButton(onClick = { onPlayLocalMusic(localMusic.shuffled().first(), localMusic.shuffled()) }) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Shuffle")
                            }
                        },
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(localMusic.take(12), key = { "loc_${it.id}" }) { track ->
                            YoinkMusicSquareCard(
                                title = track.title,
                                subtitle = track.creator,
                                artworkUrl = track.thumbnailUrl,
                                onClick = { onPlayLocalMusic(track, localMusic) },
                                size = 140.dp,
                            )
                        }
                    }
                }
            }
        }

        // Moods & Genres pills
        if (moods.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    YoinkSectionHeader(title = "Moods & Genres")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(moods.take(16), key = { "mm_${it.id}_${it.title}" }) { mood ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable {
                                    scope.launch {
                                        val s = YouTubeMusicService.getMoodShelves(mood.id, mood.params).getOrDefault(emptyList())
                                        if (s.isNotEmpty()) {
                                            homeShelves = s + homeShelves
                                        }
                                    }
                                },
                            ) {
                                Text(
                                    text = mood.title,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (loading && allShelves.isEmpty()) {
            items(2) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    YoinkShimmerBox(modifier = Modifier.width(160.dp).height(18.dp), cornerRadius = 6.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(3) {
                            YoinkShimmerBox(modifier = Modifier.size(144.dp), cornerRadius = 14.dp)
                        }
                    }
                }
            }
        } else if (allShelves.isEmpty() && !errorMsg.isNullOrBlank()) {
            item {
                YoinkStateMessage(
                    icon = Icons.Rounded.GraphicEq,
                    title = "YouTube Music offline",
                    subtitle = errorMsg.orEmpty(),
                    action = {
                        TextButton(onClick = { loadAll() }) { Text("Retry") }
                    },
                )
            }
        } else {
            items(allShelves.take(12), key = { "shelf_${it.title}" }) { shelf ->
                val playable = shelf.items.filter { it.type == YtMusicItemType.SONG || it.type == YtMusicItemType.VIDEO }
                val isCompactRows = shelf.items.size >= 4 && playable.size == shelf.items.size && shelf.title.contains("Quick", true)

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    YoinkSectionHeader(title = shelf.title)
                    if (isCompactRows) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            shelf.items.take(8).forEach { track ->
                                YoinkTrackRow(
                                    title = track.title,
                                    subtitle = track.artistName.ifBlank { track.subtitle },
                                    artworkUrl = track.artworkUrl,
                                    isPlaying = currentMediaId == "ytm_${track.id}",
                                    onClick = { onPlayMusicItem(track, playable) },
                                    onDownloadClick = { onDownloadUrl(track.watchUrl) },
                                )
                            }
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(shelf.items.take(14), key = { "${shelf.title}_${it.type}_${it.id}" }) { item ->
                                YoinkMusicSquareCard(
                                    title = item.title,
                                    subtitle = item.artistName.ifBlank { item.subtitle },
                                    artworkUrl = item.artworkUrl,
                                    isArtist = item.type == YtMusicItemType.ARTIST,
                                    onClick = {
                                        if (item.type == YtMusicItemType.SONG || item.type == YtMusicItemType.VIDEO) {
                                            onPlayMusicItem(item, playable.ifEmpty { listOf(item) })
                                        } else {
                                            onOpenCollection(item)
                                        }
                                    },
                                    size = 148.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicCollectionDetailSheet(
    item: YtMusicItem,
    currentMediaId: String?,
    onDismiss: () -> Unit,
    onPlayTracks: (List<YtMusicItem>, Int) -> Unit,
    onOpenNestedCollection: (YtMusicItem) -> Unit,
    onDownloadUrl: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var detail by remember(item.id) { mutableStateOf<YtMusicCollectionDetail?>(null) }
    var loading by remember(item.id) { mutableStateOf(true) }
    var error by remember(item.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(item.id) {
        loading = true
        error = null
        YouTubeMusicService.getCollectionDetail(item.id)
            .onSuccess { detail = it }
            .onFailure { error = it.localizedMessage ?: "Failed to load collection" }
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (error != null) {
                YoinkStateMessage(
                    icon = Icons.Rounded.Album,
                    title = "Couldn't load ${item.title}",
                    subtitle = error.orEmpty(),
                )
            } else {
                val col = detail ?: return@ModalBottomSheet
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            YoinkArtwork(
                                url = col.artworkUrl ?: item.artworkUrl,
                                contentDescription = col.title,
                                isAudio = true,
                                modifier = Modifier.size(96.dp),
                                cornerRadius = if (col.type == YtMusicItemType.ARTIST) 48.dp else 16.dp,
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = col.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = col.subtitle.ifBlank { item.subtitle },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                )
                            }
                        }
                    }

                    if (col.tracks.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = { onPlayTracks(col.tracks, 0) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Play")
                                }
                                OutlinedButton(
                                    onClick = { onPlayTracks(col.tracks.shuffled(), 0) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Shuffle")
                                }
                            }
                        }
                        items(col.tracks, key = { "ct_${it.id}" }) { track ->
                            YoinkTrackRow(
                                title = track.title,
                                subtitle = track.artistName.ifBlank { track.subtitle },
                                artworkUrl = track.artworkUrl ?: col.artworkUrl,
                                durationText = track.durationText.takeIf { it.isNotBlank() },
                                isPlaying = currentMediaId == "ytm_${track.id}",
                                onClick = { onPlayTracks(col.tracks, col.tracks.indexOf(track)) },
                                onDownloadClick = { onDownloadUrl(track.watchUrl) },
                            )
                        }
                    }

                    col.shelves.take(4).forEach { shelf ->
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                YoinkSectionHeader(title = shelf.title)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(shelf.items.take(10), key = { "cs_${shelf.title}_${it.id}" }) { nested ->
                                        YoinkMusicSquareCard(
                                            title = nested.title,
                                            subtitle = nested.artistName.ifBlank { nested.subtitle },
                                            artworkUrl = nested.artworkUrl,
                                            isArtist = nested.type == YtMusicItemType.ARTIST,
                                            onClick = {
                                                if (nested.type == YtMusicItemType.SONG || nested.type == YtMusicItemType.VIDEO) {
                                                    onPlayTracks(shelf.items.filter { it.type == YtMusicItemType.SONG || it.type == YtMusicItemType.VIDEO }, 0)
                                                } else {
                                                    onOpenNestedCollection(nested)
                                                }
                                            },
                                            size = 128.dp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
