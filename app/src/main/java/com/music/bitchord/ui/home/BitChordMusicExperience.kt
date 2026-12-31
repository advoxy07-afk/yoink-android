/*
 * Authentic BitChord Music Home, Explore, Radio, Library, Search shell and
 * floating frosted pill bottom navigation bar matching Screenshot 1, backed 100%
 * by Yoink's live YouTube Music repositories and unified Media3 playback engine.
 *
 * Adapted from BitChord (https://github.com/TeamBitChord/BitChord) — GPL-3.0 License.
 */
package com.music.bitchord.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.player.BitChordExplicitBadge
import com.music.bitchord.ui.player.BitChordPlayingBars
import com.music.bitchord.ui.player.BitChordTokens
import com.music.bitchord.ui.player.bitChordThumbnailBorder
import com.music.bitchord.ui.player.rememberBitChordArtworkMesh
import io.github.aedev.flow.R
import io.github.aedev.flow.data.music.model.ArtistDetails
import io.github.aedev.flow.data.music.model.MusicPlaylist
import io.github.aedev.flow.data.music.model.MusicTrack
import io.github.aedev.flow.innertube.pages.HomePage
import io.github.aedev.flow.innertube.pages.MoodAndGenres
import io.github.aedev.flow.ui.screens.music.MusicHomeChipStatus
import io.github.aedev.flow.ui.screens.music.MusicUiState
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class BitChordMusicTab(val label: String) {
    HOME("Home"),
    EXPLORE("Explore"),
    RADIO("Radio"),
    LIBRARY("Library"),
    SEARCH("Search"),
}

private const val TOP_PICK_RATIO = 0.75f
private const val TOP_PICK_FRACTION = 0.60f
private val TOP_PICK_MAX_WIDTH = 268.dp
private val TopPickShape = RoundedCornerShape(12.dp)
private val PageGutter = 20.dp
private const val RECENT_TRACKS_PER_COLUMN = 3

private data class BitChordPickCard(
    val id: String,
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String?,
    val secondaryImages: List<String> = emptyList(),
    val isCollage: Boolean = false,
    val isArtist: Boolean = false,
    val onClick: () -> Unit,
)

private val CollagePalettes =
    listOf(
        Color(0xFFE6194B) to Color(0xFFA80D32),
        Color(0xFF5B2EFF) to Color(0xFF28127A),
        Color(0xFF0077B6) to Color(0xFF023E8A),
        Color(0xFFC2185B) to Color(0xFF6A0A35),
        Color(0xFFD84315) to Color(0xFF7B1F0A),
        Color(0xFF2E7D32) to Color(0xFF103F15),
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BitChordMusicExperience(
    uiState: MusicUiState,
    ownPlaylists: List<MusicPlaylist>,
    likedMusic: MusicPlaylist?,
    subscriptions: List<ArtistDetails>,
    currentTrackId: String?,
    isPlaying: Boolean,
    hasActiveMiniPlayer: Boolean,
    onSongClick: (MusicTrack, List<MusicTrack>, String?) -> Unit,
    onTrackMenu: (MusicTrack) -> Unit,
    onStartRadio: (MusicTrack) -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onAllPlaylistsClick: () -> Unit,
    onAllSubscriptionsClick: () -> Unit,
    onMoodClick: (MoodAndGenres.Item?) -> Unit,
    onChipSelect: (HomePage.Chip?) -> Unit,
    onRefresh: () -> Unit,
    onSearchClick: () -> Unit,
    onRecognizeClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onBackToVideos: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val expContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(expContext) {
        com.music.bitchord.ui.settings.BitChordMusicPrefs.ensureLoaded(expContext)
    }
    var activeTab by rememberSaveable { mutableStateOf(BitChordMusicTab.HOME) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = navBottom + if (hasActiveMiniPlayer) 168.dp else 98.dp
    val haptics = LocalHapticFeedback.current

    Box(modifier = modifier.fillMaxSize().background(BitChordTokens.PureBlack)) {
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { fadeIn(tween(190)) togetherWith fadeOut(tween(150)) },
            modifier = Modifier.fillMaxSize(),
            label = "bitChordMusicTab",
        ) { tab ->
            when (tab) {
                BitChordMusicTab.HOME -> {
                    BitChordMusicHomeTab(
                        uiState = uiState,
                        ownPlaylists = ownPlaylists,
                        likedMusic = likedMusic,
                        currentTrackId = currentTrackId,
                        isPlaying = isPlaying,
                        bottomPadding = listBottomPadding,
                        onSongClick = onSongClick,
                        onTrackMenu = onTrackMenu,
                        onAlbumClick = onAlbumClick,
                        onArtistClick = onArtistClick,
                        onPlaylistClick = onPlaylistClick,
                        onChipSelect = onChipSelect,
                        onRefresh = onRefresh,
                        onOpenSettings = onOpenSettings,
                        onBackToVideos = onBackToVideos,
                    )
                }

                BitChordMusicTab.EXPLORE -> {
                    BitChordExploreTab(
                        uiState = uiState,
                        currentTrackId = currentTrackId,
                        isPlaying = isPlaying,
                        bottomPadding = listBottomPadding,
                        onSongClick = onSongClick,
                        onTrackMenu = onTrackMenu,
                        onAlbumClick = onAlbumClick,
                        onArtistClick = onArtistClick,
                        onPlaylistClick = onPlaylistClick,
                        onMoodClick = onMoodClick,
                        onBackToVideos = onBackToVideos,
                        onOpenSettings = onOpenSettings,
                    )
                }

                BitChordMusicTab.RADIO -> {
                    BitChordRadioTab(
                        uiState = uiState,
                        bottomPadding = listBottomPadding,
                        onStartRadio = onStartRadio,
                        onSongClick = onSongClick,
                        onBackToVideos = onBackToVideos,
                        onOpenSettings = onOpenSettings,
                    )
                }

                BitChordMusicTab.LIBRARY -> {
                    BitChordLibraryTab(
                        uiState = uiState,
                        ownPlaylists = ownPlaylists,
                        likedMusic = likedMusic,
                        subscriptions = subscriptions,
                        currentTrackId = currentTrackId,
                        isPlaying = isPlaying,
                        bottomPadding = listBottomPadding,
                        onSongClick = onSongClick,
                        onTrackMenu = onTrackMenu,
                        onArtistClick = onArtistClick,
                        onPlaylistClick = onPlaylistClick,
                        onAllPlaylistsClick = onAllPlaylistsClick,
                        onAllSubscriptionsClick = onAllSubscriptionsClick,
                        onBackToVideos = onBackToVideos,
                        onOpenSettings = onOpenSettings,
                    )
                }

                BitChordMusicTab.SEARCH -> {
                    BitChordSearchTab(
                        uiState = uiState,
                        currentTrackId = currentTrackId,
                        isPlaying = isPlaying,
                        bottomPadding = listBottomPadding,
                        onSearchClick = onSearchClick,
                        onRecognizeClick = onRecognizeClick,
                        onSongClick = onSongClick,
                        onTrackMenu = onTrackMenu,
                        onMoodClick = onMoodClick,
                        onBackToVideos = onBackToVideos,
                        onOpenSettings = onOpenSettings,
                    )
                }
            }
        }

        // Subtle bottom fade behind the floating pill bar & mini-player so scrolled rows dissolve gracefully
        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(navBottom + 110.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.72f),
                            1f to Color.Black.copy(alpha = 0.94f),
                        ),
                    ),
        )

        // Exact BitChord Floating Frosted Pill Bottom Navigation Bar (Screenshot 1!)
        BitChordFloatingPillBar(
            selectedTab = activeTab,
            onSelectTab = { tab ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (tab == BitChordMusicTab.SEARCH && activeTab == BitChordMusicTab.SEARCH) {
                    onSearchClick()
                } else {
                    activeTab = tab
                }
            },
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = navBottom + 10.dp)
                    .padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun BitChordFloatingPillBar(
    selectedTab: BitChordMusicTab,
    onSelectTab: (BitChordMusicTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(percent = 50)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(pillShape)
                .background(Color(0xE0141418))
                .border(0.6.dp, Color.White.copy(alpha = 0.12f), pillShape)
                .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BitChordMusicTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            val bg by animateColorAsState(
                targetValue = if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                label = "tabBg",
            )
            val tint by animateColorAsState(
                targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
                animationSpec = tween(180),
                label = "tabTint",
            )
            val icon =
                when (tab) {
                    BitChordMusicTab.HOME -> BitChordIcons.Home
                    BitChordMusicTab.EXPLORE -> BitChordIcons.TabExplore
                    BitChordMusicTab.RADIO -> BitChordIcons.TabRadio
                    BitChordMusicTab.LIBRARY -> BitChordIcons.TabLibrary
                    BitChordMusicTab.SEARCH -> BitChordIcons.TabSearch
                }
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(pillShape)
                        .background(bg)
                        .clickable { onSelectTab(tab) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = tab.label,
                    tint = tint,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tab.label,
                    color = tint,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BitChordMusicHomeTab(
    uiState: MusicUiState,
    ownPlaylists: List<MusicPlaylist>,
    likedMusic: MusicPlaylist?,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomPadding: Dp,
    onSongClick: (MusicTrack, List<MusicTrack>, String?) -> Unit,
    onTrackMenu: (MusicTrack) -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onChipSelect: (HomePage.Chip?) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onBackToVideos: () -> Unit,
) {
    val listState = rememberLazyListState()
    val selectedChip = uiState.homeChipPage?.chip
    val isInitialLoading = uiState.isLoading && uiState.trendingSongs.isEmpty() && uiState.dynamicSections.isEmpty() && uiState.forYouTracks.isEmpty()

    // Build real Top Picks cards matching Screenshot 1 (portrait 3:4 album cards + artist collage cards!)
    val topPicks =
        remember(
            uiState.newReleases,
            uiState.favoriteArtistAlbums,
            uiState.topAlbums,
            uiState.artistsForYou,
            uiState.featuredPlaylists,
            uiState.trendingSongs,
        ) {
            buildList {
                uiState.favoriteArtistAlbums.firstOrNull()?.let { album ->
                    add(
                        BitChordPickCard(
                            id = "fav_album_${album.id}",
                            eyebrow = "New from ${album.author.ifBlank { "Artist" }}",
                            title = album.title,
                            subtitle = "Album",
                            imageUrl = album.thumbnailUrl,
                            onClick = { onAlbumClick(album.id) },
                        ),
                    )
                }
                uiState.newReleases.firstOrNull()?.let { track ->
                    add(
                        BitChordPickCard(
                            id = "new_rel_${track.videoId}",
                            eyebrow = "New from ${track.artist}",
                            title = track.title,
                            subtitle = track.album.ifBlank { "Single" },
                            imageUrl = track.highResThumbnailUrl,
                            onClick = { onSongClick(track, uiState.newReleases, "New Releases") },
                        ),
                    )
                }
                uiState.artistsForYou.take(2).forEachIndexed { idx, artist ->
                    val secondary =
                        uiState.artistsForYou
                            .filter { it.channelId != artist.channelId }
                            .take(2)
                            .mapNotNull { it.thumbnailUrl.takeIf { url -> url.isNotBlank() } }
                    add(
                        BitChordPickCard(
                            id = "artist_col_${artist.channelId}",
                            eyebrow = "Featuring ${artist.name}",
                            title = "${artist.name} & Similar",
                            subtitle = "",
                            imageUrl = artist.thumbnailUrl,
                            secondaryImages = secondary,
                            isCollage = true,
                            isArtist = true,
                            onClick = { onArtistClick(artist.channelId) },
                        ),
                    )
                }
                uiState.topAlbums.take(4).forEach { album ->
                    add(
                        BitChordPickCard(
                            id = "top_album_${album.id}",
                            eyebrow = album.author.ifBlank { "Featured Album" },
                            title = album.title,
                            subtitle = if (album.trackCount > 0) "${album.trackCount} tracks" else "Album",
                            imageUrl = album.thumbnailUrl,
                            onClick = { onAlbumClick(album.id) },
                        ),
                    )
                }
                uiState.featuredPlaylists.take(3).forEach { pl ->
                    add(
                        BitChordPickCard(
                            id = "feat_pl_${pl.id}",
                            eyebrow = "Made for you",
                            title = pl.title,
                            subtitle = pl.author.ifBlank { "Playlist" },
                            imageUrl = pl.thumbnailUrl,
                            onClick = { onPlaylistClick(pl.id) },
                        ),
                    )
                }
            }.distinctBy { it.id }.take(10)
        }

    // Real Recents horizontal multi-row shelf (exact Screenshot 1 3-row compact column pager!)
    val recentsTracks =
        remember(uiState.history, uiState.listenAgain, uiState.forYouTracks, uiState.trendingSongs) {
            (uiState.history + uiState.listenAgain + uiState.forYouTracks)
                .ifEmpty { uiState.trendingSongs }
                .distinctBy { it.videoId }
                .take(15)
        }

    val homeMusicPrefs by com.music.bitchord.ui.settings.BitChordMusicPrefs.settings.collectAsState()

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing || uiState.homeChipPage?.status == MusicHomeChipStatus.REFRESHING,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = bottomPadding),
        ) {
            // Top bar: New Yoink purple Y-play brand mark + YOINK + Videos return + Settings
            item(key = "header") {
                BitChordMusicTopBar(
                    onBackToVideos = onBackToVideos,
                    onOpenSettings = onOpenSettings,
                )
            }

            // Horizontal Mood Chip Row (Podcasts, Workout, Energize, Romance, Feel good...)
            if (homeMusicPrefs.showMoodChips && uiState.homeChips.isNotEmpty()) {
                item(key = "chips") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                        contentPadding = PaddingValues(horizontal = PageGutter),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(uiState.homeChips, key = { it.title }) { chip ->
                            val isSelected = selectedChip?.title == chip.title
                            val fill by animateColorAsState(
                                targetValue = if (isSelected) Color.White else Color.White.copy(alpha = 0.11f),
                                animationSpec = tween(180),
                                label = "chipFill",
                            )
                            val labelColor by animateColorAsState(
                                targetValue = if (isSelected) Color.Black else Color.White.copy(alpha = 0.90f),
                                animationSpec = tween(180),
                                label = "chipLabel",
                            )
                            Box(
                                modifier =
                                    Modifier
                                        .height(34.dp)
                                        .clip(CircleShape)
                                        .background(fill)
                                        .clickable { onChipSelect(if (isSelected) null else chip) }
                                        .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = chip.title,
                                    color = labelColor,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            if (isInitialLoading) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = BitChordTokens.YoinkPurple, strokeWidth = 2.5.dp)
                    }
                }
                return@LazyColumn
            }

            // When a mood chip is selected, render its live chip sections
            val chipSections = uiState.homeChipPage?.sections.orEmpty()
            if (selectedChip != null && chipSections.isNotEmpty()) {
                chipSections.forEachIndexed { idx, section ->
                    if (section.tracks.isNotEmpty()) {
                        item(key = "chip_sec_${idx}_${section.title}") {
                            BitChordTrackShelf(
                                title = section.title,
                                tracks = section.tracks,
                                currentTrackId = currentTrackId,
                                isPlaying = isPlaying,
                                onSongClick = { t -> onSongClick(t, section.tracks, section.title) },
                                onTrackMenu = onTrackMenu,
                            )
                        }
                    }
                }
                return@LazyColumn
            }

            // SCREENSHOT 1: "Top Picks for You" large 3:4 portrait cards
            if (topPicks.isNotEmpty()) {
                item(key = "top-picks") {
                    Column(Modifier.padding(bottom = 26.dp)) {
                        BitChordSectionTitle("Top Picks for You")
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val cardWidth = minOf(maxWidth * TOP_PICK_FRACTION, TOP_PICK_MAX_WIDTH)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = PageGutter),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(topPicks, key = { it.id }) { pick ->
                                    BitChordTopPickCard(
                                        pick = pick,
                                        modifier = Modifier.width(cardWidth),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // SCREENSHOT 1: "Recents" 3-row horizontal compact track pager
            if (recentsTracks.isNotEmpty()) {
                item(key = "recents") {
                    BitChordMultiRowTrackShelf(
                        title = "Recents",
                        tracks = recentsTracks,
                        currentTrackId = currentTrackId,
                        isPlaying = isPlaying,
                        onSongClick = { t -> onSongClick(t, recentsTracks, "Recents") },
                        onTrackMenu = onTrackMenu,
                    )
                }
            }

            // Additional real YouTube Music shelves below Recents
            if (uiState.onRepeatTracks.isNotEmpty()) {
                item(key = "on-repeat") {
                    BitChordTrackShelf(
                        title = "On Repeat",
                        tracks = uiState.onRepeatTracks.take(15),
                        currentTrackId = currentTrackId,
                        isPlaying = isPlaying,
                        onSongClick = { t -> onSongClick(t, uiState.onRepeatTracks, "On Repeat") },
                        onTrackMenu = onTrackMenu,
                    )
                }
            }

            if (uiState.trendingSongs.isNotEmpty()) {
                item(key = "trending") {
                    BitChordTrackShelf(
                        title = "Trending Now",
                        tracks = uiState.trendingSongs.take(15),
                        currentTrackId = currentTrackId,
                        isPlaying = isPlaying,
                        onSongClick = { t -> onSongClick(t, uiState.trendingSongs, "Trending") },
                        onTrackMenu = onTrackMenu,
                    )
                }
            }

            if (uiState.featuredPlaylists.isNotEmpty()) {
                item(key = "playlists") {
                    BitChordPlaylistShelf(
                        title = "Made For You",
                        playlists = uiState.featuredPlaylists.take(12),
                        onPlaylistClick = onPlaylistClick,
                    )
                }
            }

            if (uiState.artistsForYou.isNotEmpty()) {
                item(key = "artists") {
                    BitChordArtistsShelf(
                        title = "Artists For You",
                        artists = uiState.artistsForYou.take(12),
                        onArtistClick = onArtistClick,
                    )
                }
            }

            if (uiState.newReleases.isNotEmpty()) {
                item(key = "new-releases") {
                    BitChordTrackShelf(
                        title = "New Releases",
                        tracks = uiState.newReleases.take(15),
                        currentTrackId = currentTrackId,
                        isPlaying = isPlaying,
                        onSongClick = { t -> onSongClick(t, uiState.newReleases, "New Releases") },
                        onTrackMenu = onTrackMenu,
                    )
                }
            }

            // Dynamic YouTube Music feed sections
            uiState.dynamicSections.take(6).forEachIndexed { idx, section ->
                if (section.tracks.isNotEmpty()) {
                    item(key = "dyn_${idx}_${section.title}") {
                        BitChordTrackShelf(
                            title = section.title,
                            tracks = section.tracks.take(15),
                            currentTrackId = currentTrackId,
                            isPlaying = isPlaying,
                            onSongClick = { t -> onSongClick(t, section.tracks, section.title) },
                            onTrackMenu = onTrackMenu,
                        )
                    }
                }
            }

            if (likedMusic != null || ownPlaylists.isNotEmpty()) {
                item(key = "your-playlists") {
                    val combined = buildList { likedMusic?.let { add(it) }; addAll(ownPlaylists) }
                    BitChordPlaylistShelf(
                        title = "Your Library",
                        playlists = combined.take(12),
                        onPlaylistClick = onPlaylistClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun BitChordMusicTopBar(
    onBackToVideos: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = PageGutter)
                .padding(top = 8.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.yoink_logo_mark),
            contentDescription = "Yoink Music",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(34.dp).clickable(onClick = onBackToVideos),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "YOINK",
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp,
        )
        Spacer(Modifier.weight(1f))
        // Clean pill shortcut back to Flow Video Home
        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                    .clickable(onClick = onBackToVideos),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.OndemandVideo,
                contentDescription = "Back to Videos",
                tint = Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(17.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .clickable(onClick = onOpenSettings),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = "Settings",
                tint = Color.White.copy(alpha = 0.90f),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun BitChordSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        color = Color.White,
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(horizontal = PageGutter).padding(bottom = 12.dp),
    )
}

/**
 * Exact BitChord TopPickCard (3:4 portrait, blurred bottom extension under square art OR
 * vibrant circular artist collage — matching Screenshot 1!).
 */
@Composable
private fun BitChordTopPickCard(
    pick: BitChordPickCard,
    modifier: Modifier = Modifier,
) {
    val paletteIdx = remember(pick.id) { abs(pick.title.hashCode()) % CollagePalettes.size }
    val (palTop, palBottom) = CollagePalettes[paletteIdx]
    val mesh = if (!pick.isCollage && !pick.isArtist) rememberBitChordArtworkMesh(pick.imageUrl) else null

    Box(
        modifier =
            modifier
                .aspectRatio(TOP_PICK_RATIO)
                .clip(TopPickShape)
                .bitChordThumbnailBorder(TopPickShape)
                .background(Color(0xFF18181D))
                .clickable(onClick = pick.onClick),
    ) {
        if (pick.isCollage) {
            BoxWithConstraints(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(palTop, palBottom))),
            ) {
                val w = maxWidth
                val h = maxHeight
                val imgs = listOfNotNull(pick.imageUrl) + pick.secondaryImages
                val slots =
                    when (imgs.size) {
                        0 -> emptyList()
                        1 -> listOf(Triple(0.5f, 0.34f, 0.66f))
                        2 -> listOf(Triple(0.42f, 0.30f, 0.62f), Triple(0.72f, 0.56f, 0.36f))
                        else -> listOf(Triple(0.40f, 0.27f, 0.60f), Triple(0.76f, 0.50f, 0.34f), Triple(0.46f, 0.62f, 0.28f))
                    }
                slots.zip(imgs).forEach { (slot, url) ->
                    val (cx, cy, d) = slot
                    val diam = w * d
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .offset(x = w * cx - diam / 2, y = h * cy - diam / 2)
                                .size(diam)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.22f)),
                    )
                }
            }
        } else {
            // Exact BitChord ReleaseArt: blurred lower half + square upper art dissolved via DstIn
            Box(Modifier.fillMaxSize().background(mesh?.bottomEdgeColor ?: Color.Black)) {
                if (mesh != null) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        drawImage(
                            image = mesh.blurred,
                            dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)),
                        )
                    }
                }
                AsyncImage(
                    model = pick.imageUrl,
                    contentDescription = pick.title,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    Brush.verticalGradient(0.72f to Color.Black, 1f to Color.Transparent),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                )
            }
        }

        // Subtle legibility scrim along the bottom foot for caption contrast
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.50f to Color.Transparent,
                            0.78f to Color.Black.copy(alpha = 0.42f),
                            1.0f to Color.Black.copy(alpha = 0.78f),
                        ),
                    ),
        )

        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 15.dp, vertical = 14.dp),
        ) {
            Text(
                text = pick.eyebrow,
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = pick.title,
                color = Color.White,
                fontSize = 17.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (pick.subtitle.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = pick.subtitle,
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Exact BitChord Recents horizontal multi-row compact track shelf (Screenshot 1!).
 */
@Composable
private fun BitChordMultiRowTrackShelf(
    title: String,
    tracks: List<MusicTrack>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onSongClick: (MusicTrack) -> Unit,
    onTrackMenu: (MusicTrack) -> Unit,
) {
    Column(Modifier.padding(bottom = 26.dp)) {
        BitChordSectionTitle(title)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columnWidth = (maxWidth - 48.dp).coerceIn(260.dp, 340.dp)
            LazyRow(
                contentPadding = PaddingValues(horizontal = PageGutter),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(tracks.chunked(RECENT_TRACKS_PER_COLUMN)) { column ->
                    Column(
                        modifier = Modifier.width(columnWidth),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        column.forEach { track ->
                            BitChordCompactTrackRow(
                                track = track,
                                isCurrent = track.videoId == currentTrackId,
                                isPlaying = track.videoId == currentTrackId && isPlaying,
                                onClick = { onSongClick(track) },
                                onMoreClick = { onTrackMenu(track) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BitChordCompactTrackRow(
    track: MusicTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .bitChordThumbnailBorder(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1D1D24)),
        ) {
            AsyncImage(
                model = track.listThumbnailUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (isCurrent && isPlaying) {
                BitChordPlayingBars(Modifier.align(Alignment.Center))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.isExplicit == true) {
                    BitChordExplicitBadge(tint = Color.White.copy(alpha = 0.60f))
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = track.title,
                    color = if (isCurrent) BitChordTokens.YoinkLavender else Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = track.artist,
                color = Color.White.copy(alpha = 0.60f),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMoreClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Track options",
                tint = Color.White.copy(alpha = 0.56f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun BitChordTrackShelf(
    title: String,
    tracks: List<MusicTrack>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onSongClick: (MusicTrack) -> Unit,
    onTrackMenu: (MusicTrack) -> Unit,
) {
    Column(Modifier.padding(bottom = 26.dp)) {
        BitChordSectionTitle(title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = PageGutter),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(tracks, key = { it.videoId }) { track ->
                val isCurrent = track.videoId == currentTrackId
                Column(
                    modifier =
                        Modifier
                            .width(146.dp)
                            .clickable { onSongClick(track) },
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(146.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .bitChordThumbnailBorder(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1A1A22)),
                    ) {
                        AsyncImage(
                            model = track.highResThumbnailUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (isCurrent && isPlaying) {
                            BitChordPlayingBars(Modifier.align(Alignment.Center))
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = track.title,
                        color = if (isCurrent) BitChordTokens.YoinkLavender else Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        color = Color.White.copy(alpha = 0.58f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun BitChordPlaylistShelf(
    title: String,
    playlists: List<MusicPlaylist>,
    onPlaylistClick: (String) -> Unit,
) {
    Column(Modifier.padding(bottom = 26.dp)) {
        BitChordSectionTitle(title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = PageGutter),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(playlists, key = { it.id }) { pl ->
                Column(
                    modifier =
                        Modifier
                            .width(146.dp)
                            .clickable { onPlaylistClick(pl.id) },
                ) {
                    AsyncImage(
                        model = pl.thumbnailUrl,
                        contentDescription = pl.title,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .size(146.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .bitChordThumbnailBorder(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1A1A22)),
                    )
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = pl.title,
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (pl.author.isNotBlank()) {
                        Text(
                            text = pl.author,
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BitChordArtistsShelf(
    title: String,
    artists: List<ArtistDetails>,
    onArtistClick: (String) -> Unit,
) {
    Column(Modifier.padding(bottom = 26.dp)) {
        BitChordSectionTitle(title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = PageGutter),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(artists, key = { it.channelId }) { artist ->
                Column(
                    modifier =
                        Modifier
                            .width(104.dp)
                            .clickable { onArtistClick(artist.channelId) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AsyncImage(
                        model = artist.thumbnailUrl,
                        contentDescription = artist.name,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .size(98.dp)
                                .clip(CircleShape)
                                .bitChordThumbnailBorder(CircleShape)
                                .background(Color(0xFF1D1D24)),
                    )
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = artist.name,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun BitChordExploreTab(
    uiState: MusicUiState,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomPadding: Dp,
    onSongClick: (MusicTrack, List<MusicTrack>, String?) -> Unit,
    onTrackMenu: (MusicTrack) -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onMoodClick: (MoodAndGenres.Item?) -> Unit,
    onBackToVideos: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val moodItems = remember(uiState.moodsAndGenres) { uiState.moodsAndGenres.flatMap { it.items }.take(12) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = bottomPadding),
    ) {
        item { BitChordSimpleHeader("Explore", onBackToVideos, onOpenSettings) }
        if (moodItems.isNotEmpty()) {
            item {
                BitChordSectionTitle("Moods & Genres")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = PageGutter),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(bottom = 24.dp),
                ) {
                    itemsIndexed(moodItems) { idx, item ->
                        val (c1, c2) = CollagePalettes[idx % CollagePalettes.size]
                        Box(
                            modifier =
                                Modifier
                                    .width(142.dp)
                                    .height(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.linearGradient(listOf(c1, c2)))
                                    .clickable { onMoodClick(item) }
                                    .padding(12.dp),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            Text(
                                text = item.title,
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        if (uiState.chartPlaylists.isNotEmpty()) {
            item {
                BitChordPlaylistShelf("Charts", uiState.chartPlaylists.take(12), onPlaylistClick)
            }
        }
        if (uiState.trendingSongs.isNotEmpty()) {
            item {
                BitChordMultiRowTrackShelf(
                    title = "Trending Songs",
                    tracks = uiState.trendingSongs.take(15),
                    currentTrackId = currentTrackId,
                    isPlaying = isPlaying,
                    onSongClick = { t -> onSongClick(t, uiState.trendingSongs, "Trending") },
                    onTrackMenu = onTrackMenu,
                )
            }
        }
        if (uiState.topAlbums.isNotEmpty()) {
            item {
                BitChordPlaylistShelf("Top Albums", uiState.topAlbums.take(12), onAlbumClick)
            }
        }
        if (uiState.chartArtists.isNotEmpty()) {
            item {
                BitChordArtistsShelf("Top Artists", uiState.chartArtists.take(12), onArtistClick)
            }
        }
    }
}

@Composable
private fun BitChordRadioTab(
    uiState: MusicUiState,
    bottomPadding: Dp,
    onStartRadio: (MusicTrack) -> Unit,
    onSongClick: (MusicTrack, List<MusicTrack>, String?) -> Unit,
    onBackToVideos: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val stationSeeds =
        remember(uiState.forYouTracks, uiState.onRepeatTracks, uiState.trendingSongs, uiState.history) {
            (uiState.onRepeatTracks + uiState.forYouTracks + uiState.history + uiState.trendingSongs)
                .distinctBy { it.videoId }
                .take(14)
        }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = bottomPadding),
    ) {
        item { BitChordSimpleHeader("Radio", onBackToVideos, onOpenSettings) }
        if (stationSeeds.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                    Text("Play a song to unlock personalized radio stations", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
                }
            }
        } else {
            item {
                BitChordSectionTitle("Live Stations For You")
                BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 26.dp)) {
                    val w = minOf(maxWidth * 0.56f, 240.dp)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = PageGutter),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(stationSeeds.take(6), key = { "rad_${it.videoId}" }) { seed ->
                            BitChordTopPickCard(
                                pick =
                                    BitChordPickCard(
                                        id = "rad_${seed.videoId}",
                                        eyebrow = "Yoink Radio",
                                        title = "${seed.artist} Station",
                                        subtitle = "Based on ${seed.title}",
                                        imageUrl = seed.highResThumbnailUrl,
                                        onClick = { onStartRadio(seed) },
                                    ),
                                modifier = Modifier.width(w),
                            )
                        }
                    }
                }
            }
            item {
                BitChordSectionTitle("Quick Mixes")
                Column(
                    modifier = Modifier.padding(horizontal = PageGutter),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    stationSeeds.drop(2).take(8).forEach { seed ->
                        BitChordCompactTrackRow(
                            track = seed.copy(title = "${seed.artist} Mix", artist = "Inspired by ${seed.title}"),
                            isCurrent = false,
                            isPlaying = false,
                            onClick = { onStartRadio(seed) },
                            onMoreClick = { onSongClick(seed, stationSeeds, "Radio") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BitChordLibraryTab(
    uiState: MusicUiState,
    ownPlaylists: List<MusicPlaylist>,
    likedMusic: MusicPlaylist?,
    subscriptions: List<ArtistDetails>,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomPadding: Dp,
    onSongClick: (MusicTrack, List<MusicTrack>, String?) -> Unit,
    onTrackMenu: (MusicTrack) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onAllPlaylistsClick: () -> Unit,
    onAllSubscriptionsClick: () -> Unit,
    onBackToVideos: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val libraryMusicPrefs by com.music.bitchord.ui.settings.BitChordMusicPrefs.settings.collectAsState()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = bottomPadding),
    ) {
        item { BitChordSimpleHeader("Library", onBackToVideos, onOpenSettings) }
        item {
            Column(
                modifier = Modifier.padding(horizontal = PageGutter).padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                likedMusic?.let {
                    BitChordLibraryRow(Icons.Rounded.Favorite, "Liked Music", "${it.trackCount} songs", BitChordTokens.YoinkPurple) {
                        onPlaylistClick(it.id)
                    }
                }
                BitChordLibraryRow(Icons.Rounded.QueueMusic, "Playlists", "${ownPlaylists.size} playlists", Color.White.copy(alpha = 0.85f)) {
                    onAllPlaylistsClick()
                }
                BitChordLibraryRow(Icons.Rounded.LibraryMusic, "Artists", "${subscriptions.size} following", Color.White.copy(alpha = 0.85f)) {
                    onAllSubscriptionsClick()
                }
                BitChordLibraryRow(
                    Icons.Rounded.DownloadDone,
                    "Downloaded",
                    "${uiState.downloadedTrackIds.size} offline",
                    Color.White.copy(alpha = 0.85f),
                ) {
                    onAllPlaylistsClick()
                }
                var showMusicSettingsDialog by remember { mutableStateOf(false) }
                var showSourcesDialog by remember { mutableStateOf(false) }
                BitChordLibraryRow(
                    Icons.Rounded.Tune,
                    "Music & Lyrics Settings",
                    "Smooth lyrics · Now Playing · ReplayGain",
                    BitChordTokens.YoinkLavender,
                ) {
                    showMusicSettingsDialog = true
                }
                BitChordLibraryRow(
                    Icons.Rounded.Extension,
                    "Music Sources & Plugins",
                    "HTTP addons · Qobuz · Jellyfin · WebDAV · Priority",
                    Color.White.copy(alpha = 0.85f),
                ) {
                    showSourcesDialog = true
                }
                if (showMusicSettingsDialog) {
                    androidx.compose.ui.window.Dialog(
                        onDismissRequest = { showMusicSettingsDialog = false },
                        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                    ) {
                        com.music.bitchord.ui.settings.BitChordMusicSettingsScreen(
                            onBack = { showMusicSettingsDialog = false },
                            onOpenSources = {
                                showMusicSettingsDialog = false
                                showSourcesDialog = true
                            },
                        )
                    }
                }
                if (showSourcesDialog) {
                    androidx.compose.ui.window.Dialog(
                        onDismissRequest = { showSourcesDialog = false },
                        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                    ) {
                        io.github.aedev.flow.ui.screens.settings.sources.SourcesScreen(
                            onBack = { showSourcesDialog = false },
                        )
                    }
                }
            }
        }
        if (ownPlaylists.isNotEmpty()) {
            item { BitChordPlaylistShelf("Your Playlists", ownPlaylists, onPlaylistClick) }
        }
        if (subscriptions.isNotEmpty()) {
            item { BitChordArtistsShelf("Following", subscriptions, onArtistClick) }
        }
        if (libraryMusicPrefs.showRecentHistory && uiState.history.isNotEmpty()) {
            item {
                BitChordMultiRowTrackShelf(
                    title = "Recently Played",
                    tracks = uiState.history.take(15),
                    currentTrackId = currentTrackId,
                    isPlaying = isPlaying,
                    onSongClick = { t -> onSongClick(t, uiState.history, "History") },
                    onTrackMenu = onTrackMenu,
                )
            }
        }
    }
}

@Composable
private fun BitChordLibraryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Color.White.copy(alpha = 0.54f), fontSize = 12.5.sp)
        }
        Icon(BitChordIcons.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun BitChordSearchTab(
    uiState: MusicUiState,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomPadding: Dp,
    onSearchClick: () -> Unit,
    onRecognizeClick: () -> Unit,
    onSongClick: (MusicTrack, List<MusicTrack>, String?) -> Unit,
    onTrackMenu: (MusicTrack) -> Unit,
    onMoodClick: (MoodAndGenres.Item?) -> Unit,
    onBackToVideos: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val moodItems = remember(uiState.moodsAndGenres) { uiState.moodsAndGenres.flatMap { it.items }.take(8) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = bottomPadding),
    ) {
        item { BitChordSimpleHeader("Search", onBackToVideos, onOpenSettings) }
        item {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PageGutter)
                        .padding(bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1A1A20))
                            .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onSearchClick)
                            .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.62f), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Artists, songs, lyrics, and more", color = Color.White.copy(alpha = 0.50f), fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    modifier =
                        Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1A1A20))
                            .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onRecognizeClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = "Recognize song", tint = BitChordTokens.YoinkLavender, modifier = Modifier.size(21.dp))
                }
            }
        }
        item {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val resolver = remember(ctx) { io.github.aedev.flow.data.sources.SourceResolver.getInstance(ctx) }
            val hasExternal = remember(ctx) { resolver.hasEnabledExternalSources() }
            var extQuery by remember { mutableStateOf("") }
            var extLoading by remember { mutableStateOf(false) }
            var extHasSearched by remember { mutableStateOf(false) }
            var extError by remember { mutableStateOf<String?>(null) }
            var extResults by remember { mutableStateOf<List<io.github.aedev.flow.data.sources.SourceSearchResult>>(emptyList()) }

            fun runExternalSearch() {
                val trimmed = extQuery.trim()
                if (trimmed.isBlank() || extLoading) return
                keyboardController?.hide()
                extLoading = true
                extError = null
                extHasSearched = true
                scope.launch {
                    val result = runCatching { resolver.searchExternalSources(trimmed) }
                    result
                        .onSuccess { hits -> extResults = hits }
                        .onFailure { err ->
                            extResults = emptyList()
                            extError = err.message?.takeIf(String::isNotBlank) ?: "Couldn't reach enabled sources"
                        }
                    extLoading = false
                }
            }

            val searchMusicPrefs by com.music.bitchord.ui.settings.BitChordMusicPrefs.settings.collectAsState()
            if (searchMusicPrefs.enableExternalSourceSearch && hasExternal) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter).padding(bottom = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "PLUGINS & REMOTE SOURCES",
                        color = Color.White.copy(alpha = 0.56f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.09f))
                                    .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.52f),
                                modifier = Modifier.size(18.dp),
                            )
                            androidx.compose.foundation.text.BasicTextField(
                                value = extQuery,
                                onValueChange = { extQuery = it },
                                singleLine = true,
                                textStyle =
                                    androidx.compose.ui.text.TextStyle(
                                        color = Color.White,
                                        fontSize = 14.sp,
                                    ),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(BitChordTokens.YoinkLavender),
                                keyboardOptions =
                                    androidx.compose.foundation.text.KeyboardOptions(
                                        imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                                    ),
                                keyboardActions =
                                    androidx.compose.foundation.text.KeyboardActions(
                                        onSearch = { runExternalSearch() },
                                    ),
                                modifier = Modifier.weight(1f),
                                decorationBox = { innerTextField ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (extQuery.isEmpty()) {
                                            Text(
                                                text = "Search Addons, Qobuz, Jellyfin, WebDAV…",
                                                color = Color.White.copy(alpha = 0.42f),
                                                fontSize = 13.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        innerTextField()
                                    }
                                },
                            )
                            if (extQuery.isNotEmpty()) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.14f))
                                            .clickable {
                                                extQuery = ""
                                                extResults = emptyList()
                                                extError = null
                                                extHasSearched = false
                                            },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear",
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                        Box(
                            modifier =
                                Modifier
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (extQuery.isNotBlank() && !extLoading) {
                                            BitChordTokens.YoinkLavender
                                        } else {
                                            Color.White.copy(alpha = 0.10f)
                                        },
                                    ).clickable(enabled = extQuery.isNotBlank() && !extLoading) {
                                        runExternalSearch()
                                    }.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (extLoading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                            } else {
                                Text(
                                    text = "Search",
                                    color = if (extQuery.isNotBlank()) Color(0xFF14141B) else Color.White.copy(alpha = 0.45f),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    extError?.let { msg ->
                        Text(
                            text = msg,
                            color = Color(0xFFF38BA8),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    if (!extLoading && extError == null && extHasSearched && extResults.isEmpty()) {
                        Text(
                            text = "No matching tracks found across enabled sources.",
                            color = Color.White.copy(alpha = 0.56f),
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                    extResults.take(15).forEach { hit ->
                        val asTrack =
                            MusicTrack(
                                videoId = hit.mediaId,
                                title = hit.title,
                                artist = hit.artist.ifBlank { hit.sourceName },
                                album = hit.album,
                                thumbnailUrl = hit.artworkUrl,
                                duration = hit.durationSec,
                            )
                        val qualityAccent = if (hit.advertisedQuality.isLossless) Color(0xFF94E2D5) else BitChordTokens.YoinkLavender
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF16161E))
                                    .border(0.5.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                                    .clickable {
                                        val queue =
                                            extResults.map { r ->
                                                MusicTrack(
                                                    videoId = r.mediaId,
                                                    title = r.title,
                                                    artist = r.artist.ifBlank { r.sourceName },
                                                    album = r.album,
                                                    thumbnailUrl = r.artworkUrl,
                                                    duration = r.durationSec,
                                                )
                                            }
                                        onSongClick(asTrack, queue, hit.sourceName)
                                    }.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AsyncImage(
                                model = hit.artworkUrl,
                                contentDescription = hit.title,
                                contentScale = ContentScale.Crop,
                                modifier =
                                    Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White.copy(alpha = 0.08f)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(hit.title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${hit.artist.ifBlank { "Unknown" }} · ${hit.sourceName}", color = Color.White.copy(alpha = 0.62f), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Box(
                                modifier =
                                    Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(qualityAccent.copy(alpha = 0.14f))
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = hit.advertisedQuality.label,
                                    color = qualityAccent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (moodItems.isNotEmpty()) {
            item {
                BitChordSectionTitle("Browse Categories")
                Column(
                    modifier = Modifier.padding(horizontal = PageGutter).padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    moodItems.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEachIndexed { i, mood ->
                                val (c1, c2) = CollagePalettes[(mood.title.hashCode().let(::abs) + i) % CollagePalettes.size]
                                Box(
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .height(78.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Brush.linearGradient(listOf(c1, c2)))
                                            .clickable { onMoodClick(mood) }
                                            .padding(12.dp),
                                    contentAlignment = Alignment.BottomStart,
                                ) {
                                    Text(mood.title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        if (uiState.trendingSongs.isNotEmpty()) {
            item {
                BitChordMultiRowTrackShelf(
                    title = "Popular Right Now",
                    tracks = uiState.trendingSongs.take(12),
                    currentTrackId = currentTrackId,
                    isPlaying = isPlaying,
                    onSongClick = { t -> onSongClick(t, uiState.trendingSongs, "Trending") },
                    onTrackMenu = onTrackMenu,
                )
            }
        }
    }
}

@Composable
private fun BitChordSimpleHeader(
    title: String,
    onBackToVideos: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = PageGutter)
                .padding(top = 8.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 31.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.6).sp,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable(onClick = onBackToVideos),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.OndemandVideo, contentDescription = "Back to Videos", tint = Color.White.copy(alpha = 0.88f), modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .clickable(onClick = onOpenSettings),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White.copy(alpha = 0.90f), modifier = Modifier.size(17.dp))
        }
    }
}
