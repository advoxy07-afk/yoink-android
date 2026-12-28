package com.yoink.downloader.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TrendingUp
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yoink.downloader.data.db.SearchHistoryEntity
import com.yoink.downloader.designsystem.YoinkChipButton
import com.yoink.downloader.designsystem.YoinkMusicSquareCard
import com.yoink.downloader.designsystem.YoinkSectionHeader
import com.yoink.downloader.designsystem.YoinkShimmerBox
import com.yoink.downloader.designsystem.YoinkStateMessage
import com.yoink.downloader.designsystem.YoinkTrackRow
import com.yoink.downloader.designsystem.YoinkVideoFeedRow
import com.yoink.downloader.innertube.YouTubeInnerTubeService
import com.yoink.downloader.innertube.YouTubeMusicService
import com.yoink.downloader.innertube.YtMusicItem
import com.yoink.downloader.innertube.YtMusicItemType
import com.yoink.downloader.innertube.YtMusicSearchFilter
import com.yoink.downloader.innertube.YtSearchFilter
import com.yoink.downloader.innertube.YtVideo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ExploreScope(val label: String) {
    VIDEOS("Videos"),
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    PLAYLISTS("Playlists"),
}

@Composable
fun ExploreScreen(
    searchHistory: List<SearchHistoryEntity>,
    onSaveSearchHistory: (String, String) -> Unit,
    onDeleteSearchHistory: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    onPlayVideo: (YtVideo) -> Unit,
    onDownloadUrl: (String) -> Unit,
    onPlayMusicItem: (YtMusicItem, List<YtMusicItem>) -> Unit,
    onOpenMusicCollection: (YtMusicItem) -> Unit,
    bottomContentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var query by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("") }
    var activeScope by remember { mutableStateOf(ExploreScope.VIDEOS) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var showSuggestions by remember { mutableStateOf(false) }

    var videoResults by remember { mutableStateOf<List<YtVideo>>(emptyList()) }
    var musicResults by remember { mutableStateOf<List<YtMusicItem>>(emptyList()) }
    var trendingVideos by remember { mutableStateOf<List<YtVideo>>(emptyList()) }
    var moods by remember { mutableStateOf<List<YtMusicItem>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        launch { trendingVideos = YouTubeInnerTubeService.getTrending().getOrDefault(emptyList()) }
        launch { moods = YouTubeMusicService.getMoodsAndGenres().getOrDefault(emptyList()) }
    }

    // Debounced live autocomplete suggestions
    LaunchedEffect(query, activeScope) {
        if (query.isBlank() || query == submittedQuery) {
            suggestions = emptyList()
            showSuggestions = false
            return@LaunchedEffect
        }
        delay(220L)
        suggestions = if (activeScope == ExploreScope.VIDEOS) {
            YouTubeInnerTubeService.getSuggestions(query)
        } else {
            YouTubeMusicService.getSuggestions(query)
        }
        showSuggestions = suggestions.isNotEmpty()
    }

    fun executeSearch(term: String, targetScope: ExploreScope = activeScope) {
        val clean = term.trim()
        if (clean.isEmpty()) return
        query = clean
        submittedQuery = clean
        showSuggestions = false
        focusManager.clearFocus()
        onSaveSearchHistory(clean, targetScope.name)

        isSearching = true
        searchError = null
        scope.launch {
            if (targetScope == ExploreScope.VIDEOS) {
                val res = YouTubeInnerTubeService.searchVideos(clean, YtSearchFilter.VIDEOS)
                videoResults = res.getOrDefault(emptyList())
                searchError = res.exceptionOrNull()?.localizedMessage
            } else {
                val filter = when (targetScope) {
                    ExploreScope.SONGS -> YtMusicSearchFilter.SONGS
                    ExploreScope.ALBUMS -> YtMusicSearchFilter.ALBUMS
                    ExploreScope.ARTISTS -> YtMusicSearchFilter.ARTISTS
                    ExploreScope.PLAYLISTS -> YtMusicSearchFilter.PLAYLISTS
                    else -> YtMusicSearchFilter.ALL
                }
                val res = YouTubeMusicService.search(clean, filter)
                musicResults = res.getOrDefault(emptyList())
                searchError = res.exceptionOrNull()?.localizedMessage
            }
            isSearching = false
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Explore",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    if (it.isBlank()) {
                        submittedQuery = ""
                        videoResults = emptyList()
                        musicResults = emptyList()
                    }
                },
                placeholder = {
                    Text(
                        text = "Search videos, songs, albums, artists...",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        IconButton(onClick = {
                            query = ""
                            submittedQuery = ""
                            videoResults = emptyList()
                            musicResults = emptyList()
                            suggestions = emptyList()
                        }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { executeSearch(query) }),
                modifier = Modifier.fillMaxWidth(),
            )

            // Scope filter pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExploreScope.entries.forEach { s ->
                    YoinkChipButton(
                        label = s.label,
                        selected = activeScope == s,
                        onClick = {
                            activeScope = s
                            if (submittedQuery.isNotBlank()) {
                                executeSearch(submittedQuery, s)
                            }
                        },
                    )
                }
            }
        }

        // Main scrollable content
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 24.dp + bottomContentPadding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (showSuggestions && suggestions.isNotEmpty()) {
                items(suggestions) { sug ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { executeSearch(sug) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        Text(text = sug, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.NorthWest, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                }
            } else if (submittedQuery.isNotBlank()) {
                if (isSearching) {
                    items(5) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            YoinkShimmerBox(modifier = Modifier.size(if (activeScope == ExploreScope.VIDEOS) 96.dp else 54.dp, 54.dp), cornerRadius = 10.dp)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                YoinkShimmerBox(modifier = Modifier.fillMaxWidth(0.85f).height(14.dp), cornerRadius = 6.dp)
                                YoinkShimmerBox(modifier = Modifier.fillMaxWidth(0.55f).height(11.dp), cornerRadius = 6.dp)
                            }
                        }
                    }
                } else if (!searchError.isNullOrBlank()) {
                    item {
                        YoinkStateMessage(
                            icon = Icons.Rounded.Search,
                            title = "Search failed",
                            subtitle = searchError.orEmpty(),
                        )
                    }
                } else if (activeScope == ExploreScope.VIDEOS) {
                    if (videoResults.isEmpty()) {
                        item {
                            YoinkStateMessage(
                                icon = Icons.Rounded.Search,
                                title = "No videos found",
                                subtitle = "Try another keyword or switch tabs.",
                            )
                        }
                    } else {
                        items(videoResults, key = { "sv_${it.id}" }) { video ->
                            YoinkVideoFeedRow(
                                title = video.title,
                                channel = video.channelName,
                                metaLine = listOf(video.viewCountText, video.publishedText).filter { it.isNotBlank() }.joinToString(" · "),
                                thumbnailUrl = video.thumbnailUrl,
                                channelAvatarUrl = video.channelAvatarUrl,
                                durationSeconds = video.durationSeconds,
                                badge = if (video.isLive) "LIVE" else if (video.isShort) "SHORT" else null,
                                onClick = { onPlayVideo(video) },
                                onDownloadClick = { onDownloadUrl(video.watchUrl) },
                            )
                        }
                    }
                } else {
                    if (musicResults.isEmpty()) {
                        item {
                            YoinkStateMessage(
                                icon = Icons.Rounded.Search,
                                title = "No music results",
                                subtitle = "Try another keyword or switch filter.",
                            )
                        }
                    } else {
                        items(musicResults, key = { "sm_${it.type}_${it.id}" }) { item ->
                            val isPlayable = item.type == YtMusicItemType.SONG || item.type == YtMusicItemType.VIDEO
                            YoinkTrackRow(
                                title = item.title,
                                subtitle = item.subtitle.ifBlank { item.artistName },
                                artworkUrl = item.artworkUrl,
                                durationText = item.durationText.takeIf { it.isNotBlank() },
                                isCircularArt = item.type == YtMusicItemType.ARTIST,
                                onClick = {
                                    if (isPlayable) {
                                        onPlayMusicItem(item, musicResults.filter { it.type == YtMusicItemType.SONG || it.type == YtMusicItemType.VIDEO })
                                    } else {
                                        onOpenMusicCollection(item)
                                    }
                                },
                                onDownloadClick = if (isPlayable) ({ onDownloadUrl(item.watchUrl) }) else null,
                            )
                        }
                    }
                }
            } else {
                // Empty search state: History + Moods + Trending
                if (searchHistory.isNotEmpty()) {
                    item {
                        YoinkSectionHeader(
                            title = "Recent Searches",
                            trailing = {
                                TextButton(onClick = onClearSearchHistory) { Text("Clear") }
                            },
                        )
                    }
                    items(searchHistory.take(5), key = { "sh_${it.query}" }) { h ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { executeSearch(h.query) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Text(
                                text = h.query,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(onClick = { onDeleteSearchHistory(h.query) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                if (moods.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            YoinkSectionHeader(title = "Moods & Genres")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(moods.take(18), key = { "mood_${it.id}_${it.title}" }) { mood ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.clickable {
                                            activeScope = ExploreScope.SONGS
                                            executeSearch(mood.title, ExploreScope.SONGS)
                                        },
                                    ) {
                                        Text(
                                            text = mood.title,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onBackground,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Trending Now",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
                items(trendingVideos.take(15), key = { "tr_${it.id}" }) { video ->
                    YoinkVideoFeedRow(
                        title = video.title,
                        channel = video.channelName,
                        metaLine = listOf(video.viewCountText, video.publishedText).filter { it.isNotBlank() }.joinToString(" · "),
                        thumbnailUrl = video.thumbnailUrl,
                        channelAvatarUrl = video.channelAvatarUrl,
                        durationSeconds = video.durationSeconds,
                        onClick = { onPlayVideo(video) },
                        onDownloadClick = { onDownloadUrl(video.watchUrl) },
                    )
                }
                item { Spacer(Modifier.height(4.dp)) }
            }
        }
    }
}
