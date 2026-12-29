package io.github.aedev.flow.ui.screens.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.home.BitChordMusicExperience
import io.github.aedev.flow.data.music.model.MusicTrack
import io.github.aedev.flow.innertube.pages.MoodAndGenres
import io.github.aedev.flow.player.EnhancedMusicPlayerManager
import io.github.aedev.flow.ui.components.music.sheet.LocalMusicMenus

/**
 * Music destination — hosts the authentic BitChord/ReChord music experience
 * (pure-black Music Home, Top Picks for You, Recents multi-row shelf, Explore,
 * Radio, Library, Search, and floating pill navigation bar) backed directly by
 * Flow's live YouTube Music repositories and unified Media3 playback engine.
 */
@Composable
fun EnhancedMusicScreen(
    onSongClick: (MusicTrack, List<MusicTrack>, String?) -> Unit,
    onVideoClick: (MusicTrack) -> Unit = {},
    onArtistClick: (String) -> Unit = {},
    onSearchClick: () -> Unit = {},
    onRecognizeClick: () -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    onMoodsClick: (MoodAndGenres.Item?) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    onAllPlaylistsClick: () -> Unit = {},
    onAllSubscriptionsClick: () -> Unit = {},
    onStartRadio: (MusicTrack) -> Unit = { track -> onSongClick(track, listOf(track), "Radio") },
    onOpenSettings: () -> Unit = {},
    onBackToVideos: () -> Unit = {},
    showRecognize: Boolean = true,
    viewModel: MusicViewModel = sharedMusicViewModel(),
    libraryViewModel: MusicHomeLibraryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val ownPlaylists by libraryViewModel.playlists.collectAsStateWithLifecycle()
    val likedMusic by libraryViewModel.likedMusic.collectAsStateWithLifecycle()
    val musicSubscriptions by libraryViewModel.subscriptions.collectAsStateWithLifecycle()
    val currentTrack by EnhancedMusicPlayerManager.currentTrack.collectAsStateWithLifecycle()
    val playerState by EnhancedMusicPlayerManager.playerState.collectAsStateWithLifecycle()
    val musicMenus = LocalMusicMenus.current

    BitChordMusicExperience(
        uiState = uiState,
        ownPlaylists = ownPlaylists,
        likedMusic = likedMusic,
        subscriptions = musicSubscriptions,
        currentTrackId = currentTrack?.videoId,
        isPlaying = playerState.isPlaying,
        hasActiveMiniPlayer = currentTrack != null,
        onSongClick = onSongClick,
        onTrackMenu = { track -> musicMenus.openSong(track) },
        onStartRadio = onStartRadio,
        onAlbumClick = onAlbumClick,
        onArtistClick = onArtistClick,
        onPlaylistClick = onPlaylistClick,
        onAllPlaylistsClick = onAllPlaylistsClick,
        onAllSubscriptionsClick = onAllSubscriptionsClick,
        onMoodClick = onMoodsClick,
        onChipSelect = { chip -> viewModel.setHomeChip(chip) },
        onRefresh = { viewModel.refresh() },
        onSearchClick = onSearchClick,
        onRecognizeClick = onRecognizeClick,
        onOpenSettings = onOpenSettings,
        onBackToVideos = onBackToVideos,
    )
}
