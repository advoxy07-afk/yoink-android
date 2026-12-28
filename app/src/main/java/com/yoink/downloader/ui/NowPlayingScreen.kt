/*
 * Now Playing experience featuring Default, Vinyl, Poster, and Tape Deck skins.
 * Inspired by ReChord (https://github.com/dabestakoh/ReChord, GPL-3.0),
 * BitChord (GPL-3.0), and Mochy Music by @realidkroo (GPL-3.0).
 */
package com.yoink.downloader.ui

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.yoink.downloader.core.Formatters
import com.yoink.downloader.data.settings.PlayerSkin
import com.yoink.downloader.data.settings.YoinkSettings
import com.yoink.downloader.designsystem.YoinkArtwork
import com.yoink.downloader.designsystem.YoinkColors
import com.yoink.downloader.lyrics.LyricsRepository
import com.yoink.downloader.lyrics.ResolvedLyrics
import com.yoink.downloader.playback.PlaybackUiState
import com.yoink.downloader.storage.StorageHelper
import com.yoink.downloader.ui.player.MeshGradientBackdrop
import com.yoink.downloader.ui.player.PosterArtworkArc
import com.yoink.downloader.ui.player.TapeDeckStage
import com.yoink.downloader.ui.player.VinylStage
import com.yoink.downloader.ui.player.formatRemaining
import kotlinx.coroutines.launch

@Composable
fun NowPlayingScreen(
    playbackState: PlaybackUiState,
    settings: YoinkSettings,
    lyricsRepository: LyricsRepository,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onToggleFavorite: (String, Boolean) -> Unit,
    onOpenQueue: () -> Unit,
    onSetSkin: (PlayerSkin) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val item = playbackState.currentItem ?: return

    var lyricsOverlayOpen by remember { mutableStateOf(settings.defaultLyricsMode) }
    var resolvedLyrics by remember(item.id) { mutableStateOf<ResolvedLyrics?>(null) }
    var lyricsLoading by remember(item.id) { mutableStateOf(false) }
    var localOffsetMs by remember(item.id) { mutableLongStateOf(0L) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSkinMenu by remember { mutableStateOf(false) }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxVol = remember { (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1) }
    var volumeFraction by remember {
        mutableFloatStateOf((audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 8) / maxVol.toFloat())
    }
    val outputDeviceLabel = remember(playbackState.currentItem?.id) {
        detectAudioOutputLabel(audioManager)
    }

    val lrcPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (!text.isNullOrBlank()) {
                    val imported = lyricsRepository.importLyricsText(item.id, text)
                    if (imported != null) {
                        resolvedLyrics = imported
                        localOffsetMs = imported.userOffsetMs
                        lyricsOverlayOpen = true
                    }
                }
            }
        }
    }

    // Load lyrics from cache / sidecar / YouTube Music timed lyrics / LRCLIB
    LaunchedEffect(item.id, settings.lyricsEnabled, settings.autoLyricsSearch) {
        if (!settings.lyricsEnabled) {
            resolvedLyrics = null
            return@LaunchedEffect
        }
        lyricsLoading = true
        val res = lyricsRepository.loadLyricsForTrack(
            mediaId = item.id,
            title = item.title,
            artist = item.creator,
            durationSeconds = item.durationSeconds,
            localFilePath = item.filePath,
            videoId = playbackState.currentMedia?.videoId,
            autoSearchOnline = settings.autoLyricsSearch,
        )
        resolvedLyrics = res
        localOffsetMs = res?.userOffsetMs ?: 0L
        lyricsLoading = false
    }

    val activeLyricIndex = remember(resolvedLyrics, playbackState.positionMs, localOffsetMs, settings.lyricsOffsetMs) {
        resolvedLyrics?.parsed?.activeIndex(
            playbackMs = playbackState.positionMs,
            extraOffsetMs = localOffsetMs + settings.lyricsOffsetMs,
        ) ?: -1
    }
    val activeLyricText = if (resolvedLyrics?.parsed?.isSynced == true && activeLyricIndex >= 0) {
        resolvedLyrics?.parsed?.lines?.getOrNull(activeLyricIndex)?.text.orEmpty()
    } else {
        ""
    }

    val skin = settings.playerSkin
    val accentInk = if (settings.artworkBackgroundEffects) playbackState.artworkAccentColor else MaterialTheme.colorScheme.primary
    val audioSpec = playbackState.audioSpecLine.ifBlank { item.formatLabel }

    fun cycleSkin() {
        val all = PlayerSkin.entries
        val next = all[(all.indexOf(skin) + 1) % all.size]
        onSetSkin(next)
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF07080C))) {
        // ReChord 4-blob smootherstep mesh gradient backdrop
        MeshGradientBackdrop(
            colors = playbackState.meshColors,
            trackKey = item.id,
            enabled = settings.artworkBackgroundEffects,
        )

        if (lyricsOverlayOpen) {
            // Full-screen synced lyrics drawer mode
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    YoinkArtwork(
                        url = item.thumbnailUrl,
                        contentDescription = item.title,
                        isAudio = true,
                        modifier = Modifier.size(46.dp),
                        cornerRadius = 10.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.creator,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { onToggleFavorite(item.id, !item.isFavorite) }) {
                        Icon(
                            imageVector = if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (item.isFavorite) accentInk else Color.White.copy(alpha = 0.8f),
                        )
                    }
                    IconButton(onClick = { lyricsOverlayOpen = false }) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close lyrics", tint = Color.White)
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    ReChordFullLyricsView(
                        resolved = resolvedLyrics,
                        loading = lyricsLoading,
                        activeIndex = activeLyricIndex,
                        accentColor = accentInk,
                        fontSizeSp = settings.lyricsFontSizeSp,
                        autoScroll = settings.lyricsAutoScroll,
                        offsetMs = localOffsetMs,
                        onLineClick = { ts -> onSeekTo((ts - localOffsetMs - settings.lyricsOffsetMs).coerceAtLeast(0L)) },
                        onAdjustOffset = { delta ->
                            val updated = localOffsetMs + delta
                            localOffsetMs = updated
                            scope.launch { lyricsRepository.saveOffset(item.id, updated) }
                        },
                        onImportLrc = { lrcPicker.launch(arrayOf("text/*", "application/octet-stream")) },
                        onSearchOnline = {
                            scope.launch {
                                lyricsLoading = true
                                val res = lyricsRepository.loadLyricsForTrack(
                                    mediaId = item.id,
                                    title = item.title,
                                    artist = item.creator,
                                    durationSeconds = item.durationSeconds,
                                    localFilePath = item.filePath,
                                    videoId = playbackState.currentMedia?.videoId,
                                    autoSearchOnline = true,
                                    forceOnlineRefresh = true,
                                )
                                resolvedLyrics = res
                                localOffsetMs = res?.userOffsetMs ?: 0L
                                lyricsLoading = false
                            }
                        },
                    )
                }

                // Compact transport bar at bottom of lyrics view
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SlimProgressSlider(
                        progress = playbackState.progress,
                        accent = accentInk,
                        onSeek = { frac ->
                            if (playbackState.durationMs > 0L) onSeekTo((frac * playbackState.durationMs).toLong())
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onPrevious) {
                            Icon(Icons.Rounded.FastRewind, "Previous", tint = accentInk, modifier = Modifier.size(34.dp))
                        }
                        IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(56.dp)) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = accentInk,
                                modifier = Modifier.size(46.dp),
                            )
                        }
                        IconButton(onClick = onNext) {
                            Icon(Icons.Rounded.FastForward, "Next", tint = accentInk, modifier = Modifier.size(34.dp))
                        }
                    }
                }
            }
        } else {
            AnimatedContent(
                targetState = skin,
                transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) },
                label = "playerSkinSwitch",
            ) { activeSkin ->
                when (activeSkin) {
                    PlayerSkin.DEFAULT -> DefaultReChordPlayer(
                        playbackState = playbackState,
                        audioSpec = audioSpec,
                        activeLyric = activeLyricText,
                        hasLyrics = resolvedLyrics != null,
                        accentInk = accentInk,
                        volumeFraction = volumeFraction,
                        outputDeviceLabel = outputDeviceLabel,
                        showMoreMenu = showMoreMenu,
                        showSkinMenu = showSkinMenu,
                        currentSkin = activeSkin,
                        onSetMoreMenu = { showMoreMenu = it },
                        onSetSkinMenu = { showSkinMenu = it },
                        onSelectSkin = onSetSkin,
                        onDismiss = onDismiss,
                        onOpenLyrics = { lyricsOverlayOpen = true },
                        onToggleFavorite = { onToggleFavorite(item.id, !item.isFavorite) },
                        onTogglePlayPause = onTogglePlayPause,
                        onSeekFraction = { frac ->
                            if (playbackState.durationMs > 0L) onSeekTo((frac * playbackState.durationMs).toLong())
                        },
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onVolumeChange = { frac ->
                            volumeFraction = frac
                            audioManager?.setStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                (frac * maxVol).toInt().coerceIn(0, maxVol),
                                0,
                            )
                        },
                        onOpenOutput = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                        },
                        onOpenQueue = onOpenQueue,
                        onSetSpeed = onSetSpeed,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onImportLrc = { lrcPicker.launch(arrayOf("text/*", "application/octet-stream")) },
                        onShare = {
                            item.filePath?.let { p ->
                                StorageHelper.createShareFileIntent(context, p)?.let {
                                    runCatching { context.startActivity(Intent.createChooser(it, "Share")) }
                                }
                            }
                        },
                    )

                    PlayerSkin.VINYL, PlayerSkin.TAPE_DECK -> HardwareReChordPlayer(
                        isVinyl = activeSkin == PlayerSkin.VINYL,
                        playbackState = playbackState,
                        audioSpec = audioSpec,
                        activeLyric = activeLyricText,
                        accentInk = accentInk,
                        volumeFraction = volumeFraction,
                        outputDeviceLabel = outputDeviceLabel,
                        showMoreMenu = showMoreMenu,
                        onSetMoreMenu = { showMoreMenu = it },
                        onCycleSkin = { cycleSkin() },
                        onSelectSkin = onSetSkin,
                        onOpenLyrics = { lyricsOverlayOpen = true },
                        onToggleFavorite = { onToggleFavorite(item.id, !item.isFavorite) },
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onVolumeChange = { frac ->
                            volumeFraction = frac
                            audioManager?.setStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                (frac * maxVol).toInt().coerceIn(0, maxVol),
                                0,
                            )
                        },
                        onOpenOutput = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                        },
                        onOpenQueue = onOpenQueue,
                        onDismiss = onDismiss,
                        onSetSpeed = onSetSpeed,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onImportLrc = { lrcPicker.launch(arrayOf("text/*", "application/octet-stream")) },
                        onShare = {
                            item.filePath?.let { p ->
                                StorageHelper.createShareFileIntent(context, p)?.let {
                                    runCatching { context.startActivity(Intent.createChooser(it, "Share")) }
                                }
                            }
                        },
                    )

                    PlayerSkin.POSTER -> PosterReChordPlayer(
                        playbackState = playbackState,
                        audioSpec = audioSpec,
                        resolvedLyrics = resolvedLyrics,
                        activeLyricIndex = activeLyricIndex,
                        accentInk = accentInk,
                        volumeFraction = volumeFraction,
                        outputDeviceLabel = outputDeviceLabel,
                        showMoreMenu = showMoreMenu,
                        onSetMoreMenu = { showMoreMenu = it },
                        onCycleSkin = { cycleSkin() },
                        onSelectSkin = onSetSkin,
                        onOpenLyrics = { lyricsOverlayOpen = true },
                        onToggleFavorite = { onToggleFavorite(item.id, !item.isFavorite) },
                        onTogglePlayPause = onTogglePlayPause,
                        onSeekFraction = { frac ->
                            if (playbackState.durationMs > 0L) onSeekTo((frac * playbackState.durationMs).toLong())
                        },
                        onLineClick = { ts -> onSeekTo((ts - localOffsetMs - settings.lyricsOffsetMs).coerceAtLeast(0L)) },
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onVolumeChange = { frac ->
                            volumeFraction = frac
                            audioManager?.setStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                (frac * maxVol).toInt().coerceIn(0, maxVol),
                                0,
                            )
                        },
                        onOpenOutput = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                        },
                        onOpenQueue = onOpenQueue,
                        onSetSpeed = onSetSpeed,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onImportLrc = { lrcPicker.launch(arrayOf("text/*", "application/octet-stream")) },
                        onShare = {
                            item.filePath?.let { p ->
                                StorageHelper.createShareFileIntent(context, p)?.let {
                                    runCatching { context.startActivity(Intent.createChooser(it, "Share")) }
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
private fun DefaultReChordPlayer(
    playbackState: PlaybackUiState,
    audioSpec: String,
    activeLyric: String,
    hasLyrics: Boolean,
    accentInk: Color,
    volumeFraction: Float,
    outputDeviceLabel: String,
    showMoreMenu: Boolean,
    showSkinMenu: Boolean,
    currentSkin: PlayerSkin,
    onSetMoreMenu: (Boolean) -> Unit,
    onSetSkinMenu: (Boolean) -> Unit,
    onSelectSkin: (PlayerSkin) -> Unit,
    onDismiss: () -> Unit,
    onOpenLyrics: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenOutput: () -> Unit,
    onOpenQueue: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onImportLrc: () -> Unit,
    onShare: () -> Unit,
) {
    val item = playbackState.currentItem ?: return
    Box(modifier = Modifier.fillMaxSize()) {
        // Edge-to-edge top artwork fading seamlessly into the mesh backdrop (exact ReChord Default look)
        Box(modifier = Modifier.fillMaxWidth().height(430.dp)) {
            if (!item.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color.Black.copy(alpha = 0.25f),
                            0.42f to Color.Transparent,
                            0.74f to Color.Black.copy(alpha = 0.35f),
                            1.00f to Color(0xFF0A0B0F).copy(alpha = 0.92f),
                        )
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Subtle drag handle + Playing from label
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 38.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.65f)),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Playing from ${item.platform}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.85f),
                )
            }

            Spacer(Modifier.weight(1f))

            // Audio specs line centered above title (like ReChord)
            Text(
                text = audioSpec,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.4.sp),
                color = Color.White.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))

            // Title + Artist + circular glass Heart / More buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 23.sp),
                        color = accentInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.creator,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp),
                        color = accentInk.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                CircularGlassButton(
                    icon = if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (item.isFavorite) accentInk else Color.White,
                    onClick = onToggleFavorite,
                )
                Box {
                    CircularGlassButton(
                        icon = Icons.Rounded.MoreHoriz,
                        contentDescription = "More",
                        tint = Color.White,
                        onClick = { onSetMoreMenu(true) },
                    )
                    PlayerMoreMenu(
                        expanded = showMoreMenu,
                        playbackState = playbackState,
                        currentSkin = currentSkin,
                        onDismiss = { onSetMoreMenu(false) },
                        onSelectSkin = { onSelectSkin(it) },
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onSetSpeed = onSetSpeed,
                        onImportLrc = onImportLrc,
                        onShare = onShare,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Single-line synced lyric preview (tappable to open full lyrics!)
            if (activeLyric.isNotBlank() || hasLyrics) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenLyrics)
                        .padding(horizontal = 24.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = activeLyric.ifBlank { "Tap to open lyrics" },
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                        ),
                        color = accentInk.copy(alpha = 0.90f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = accentInk.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
            } else {
                Spacer(Modifier.height(16.dp))
            }

            // Sleek seek bar + timestamps + format quality label
            Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                SlimProgressSlider(
                    progress = playbackState.progress,
                    accent = accentInk,
                    onSeek = onSeekFraction,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = Formatters.formatDuration((playbackState.positionMs / 1000L).toInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = accentInk.copy(alpha = 0.85f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = item.container.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.65f),
                        )
                    }
                    Text(
                        text = Formatters.formatDuration((playbackState.durationMs / 1000L).toInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = accentInk.copy(alpha = 0.85f),
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            // Bold ReChord-style main transport row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPrevious, modifier = Modifier.size(64.dp)) {
                    Icon(
                        Icons.Rounded.FastRewind,
                        contentDescription = "Previous",
                        tint = accentInk,
                        modifier = Modifier.size(48.dp),
                    )
                }
                IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(76.dp)) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                        tint = accentInk,
                        modifier = Modifier.size(62.dp),
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(64.dp)) {
                    Icon(
                        Icons.Rounded.FastForward,
                        contentDescription = "Next",
                        tint = accentInk,
                        modifier = Modifier.size(48.dp),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Real hardware volume bar
            ReChordVolumeRow(
                volumeFraction = volumeFraction,
                accent = accentInk,
                onVolumeChange = onVolumeChange,
            )

            Spacer(Modifier.height(10.dp))

            // Bottom dock: Lyrics | Skin Switcher | Output | Queue
            ReChordBottomDock(
                accent = accentInk,
                outputDeviceLabel = outputDeviceLabel,
                onOpenLyrics = onOpenLyrics,
                onOpenOutput = onOpenOutput,
                onOpenQueue = onOpenQueue,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun HardwareReChordPlayer(
    isVinyl: Boolean,
    playbackState: PlaybackUiState,
    audioSpec: String,
    activeLyric: String,
    accentInk: Color,
    volumeFraction: Float,
    outputDeviceLabel: String,
    showMoreMenu: Boolean,
    onSetMoreMenu: (Boolean) -> Unit,
    onCycleSkin: () -> Unit,
    onSelectSkin: (PlayerSkin) -> Unit,
    onOpenLyrics: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenOutput: () -> Unit,
    onOpenQueue: () -> Unit,
    onDismiss: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onImportLrc: () -> Unit,
    onShare: () -> Unit,
) {
    val item = playbackState.currentItem ?: return
    val currentSkin = if (isVinyl) PlayerSkin.VINYL else PlayerSkin.TAPE_DECK

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-height vinyl or reel-to-reel stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(480.dp)
                .padding(top = 8.dp),
        ) {
            if (isVinyl) {
                VinylStage(
                    artworkUrl = item.thumbnailUrl,
                    accentTint = accentInk,
                    isPlaying = playbackState.isPlaying,
                    progress = playbackState.progress,
                )
            } else {
                TapeDeckStage(
                    artworkUrl = item.thumbnailUrl,
                    isPlaying = playbackState.isPlaying,
                    progress = playbackState.progress,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Subtle top handle tap-to-close
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
                    .padding(top = 8.dp, bottom = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 38.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.55f)),
                )
            }

            Spacer(Modifier.weight(1f))

            // Right-side vertical circular action rail (ReChord Vinyl & Tape Deck signature!)
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(0.76f)
                        .padding(start = 22.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 23.sp),
                        color = accentInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.creator,
                        style = MaterialTheme.typography.bodyLarge,
                        color = accentInk.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Playing from ${item.platform}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentInk.copy(alpha = 0.58f),
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(onClick = onOpenLyrics),
                    ) {
                        Text(
                            text = activeLyric.ifBlank { "Tap for lyrics" },
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = accentInk.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = accentInk.copy(alpha = 0.65f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularGlassButton(
                        icon = Icons.Rounded.Album,
                        contentDescription = "Switch player skin",
                        tint = Color.White,
                        onClick = onCycleSkin,
                    )
                    Box {
                        CircularGlassButton(
                            icon = Icons.Rounded.MoreHoriz,
                            contentDescription = "More",
                            tint = Color.White,
                            onClick = { onSetMoreMenu(true) },
                        )
                        PlayerMoreMenu(
                            expanded = showMoreMenu,
                            playbackState = playbackState,
                            currentSkin = currentSkin,
                            onDismiss = { onSetMoreMenu(false) },
                            onSelectSkin = onSelectSkin,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onSetSpeed = onSetSpeed,
                            onImportLrc = onImportLrc,
                            onShare = onShare,
                        )
                    }
                    CircularGlassButton(
                        icon = if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (item.isFavorite) accentInk else Color.White,
                        onClick = onToggleFavorite,
                    )
                    CircularGlassButton(
                        icon = Icons.Rounded.FastRewind,
                        contentDescription = "Previous",
                        tint = accentInk,
                        onClick = onPrevious,
                    )
                    CircularGlassButton(
                        icon = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = accentInk,
                        onClick = onTogglePlayPause,
                        sizeDp = 46,
                    )
                    CircularGlassButton(
                        icon = Icons.Rounded.FastForward,
                        contentDescription = "Next",
                        tint = accentInk,
                        onClick = onNext,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = audioSpec,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            ReChordVolumeRow(
                volumeFraction = volumeFraction,
                accent = accentInk,
                onVolumeChange = onVolumeChange,
            )
            Spacer(Modifier.height(6.dp))
            ReChordBottomDock(
                accent = accentInk,
                outputDeviceLabel = outputDeviceLabel,
                onOpenLyrics = onOpenLyrics,
                onOpenOutput = onOpenOutput,
                onOpenQueue = onOpenQueue,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun PosterReChordPlayer(
    playbackState: PlaybackUiState,
    audioSpec: String,
    resolvedLyrics: ResolvedLyrics?,
    activeLyricIndex: Int,
    accentInk: Color,
    volumeFraction: Float,
    outputDeviceLabel: String,
    showMoreMenu: Boolean,
    onSetMoreMenu: (Boolean) -> Unit,
    onCycleSkin: () -> Unit,
    onSelectSkin: (PlayerSkin) -> Unit,
    onOpenLyrics: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onLineClick: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenOutput: () -> Unit,
    onOpenQueue: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onImportLrc: () -> Unit,
    onShare: () -> Unit,
) {
    val item = playbackState.currentItem ?: return
    val lines = resolvedLyrics?.parsed?.lines.orEmpty()
    val startIdx = activeLyricIndex.coerceAtLeast(0)
    val previewLines = if (lines.isNotEmpty()) lines.subList(startIdx, minOf(startIdx + 3, lines.size)) else emptyList()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
    ) {
        // Sweeping top artwork clipped along quadratic arc + interactive curved seek bar
        Box(modifier = Modifier.fillMaxWidth().height(340.dp)) {
            PosterArtworkArc(
                artworkUrl = item.thumbnailUrl,
                progress = playbackState.progress,
                durationMs = playbackState.durationMs,
                positionMs = playbackState.positionMs,
                accentColor = accentInk,
                onSeekFraction = onSeekFraction,
            )
            Text(
                text = Formatters.formatDuration((playbackState.positionMs / 1000L).toInt()),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 0.dp),
            )
            Text(
                text = formatRemaining(playbackState.positionMs, playbackState.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 92.dp),
            )
        }

        Spacer(Modifier.height(10.dp))

        // Expressive multi-line synced lyrics + right-side transport rail
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(0.78f)
                    .padding(start = 22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (previewLines.isNotEmpty()) {
                    previewLines.forEachIndexed { offset, line ->
                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = if (offset == 0) 25.sp else 21.sp,
                                lineHeight = if (offset == 0) 30.sp else 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                            ),
                            color = if (offset == 0) Color.White else Color.White.copy(alpha = 0.34f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable {
                                if (resolvedLyrics?.parsed?.isSynced == true) onLineClick(line.timestampMs)
                                else onOpenLyrics()
                            },
                        )
                    }
                } else {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp),
                        color = Color.White,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = onOpenLyrics),
                    )
                    Text(
                        text = "Tap the quote button to load lyrics",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.55f),
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = accentInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.creator,
                    style = MaterialTheme.typography.bodyMedium,
                    color = accentInk.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularGlassButton(Icons.Rounded.Album, "Switch skin", Color.White, onCycleSkin)
                Box {
                    CircularGlassButton(Icons.Rounded.MoreHoriz, "More", Color.White, onClick = { onSetMoreMenu(true) })
                    PlayerMoreMenu(
                        expanded = showMoreMenu,
                        playbackState = playbackState,
                        currentSkin = PlayerSkin.POSTER,
                        onDismiss = { onSetMoreMenu(false) },
                        onSelectSkin = onSelectSkin,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onSetSpeed = onSetSpeed,
                        onImportLrc = onImportLrc,
                        onShare = onShare,
                    )
                }
                CircularGlassButton(
                    icon = if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (item.isFavorite) accentInk else Color.White,
                    onClick = onToggleFavorite,
                )
                CircularGlassButton(Icons.Rounded.FastRewind, "Previous", accentInk, onPrevious)
                CircularGlassButton(
                    icon = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = accentInk,
                    onClick = onTogglePlayPause,
                    sizeDp = 46,
                )
                CircularGlassButton(Icons.Rounded.FastForward, "Next", accentInk, onNext)
            }
        }

        Text(
            text = audioSpec,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            textAlign = TextAlign.Center,
        )
        ReChordVolumeRow(volumeFraction, accentInk, onVolumeChange)
        ReChordBottomDock(accentInk, outputDeviceLabel, onOpenLyrics, onOpenOutput, onOpenQueue)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CircularGlassButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    sizeDp: Int = 40,
) {
    Surface(
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.14f),
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size((sizeDp * 0.50f).dp),
            )
        }
    }
}

@Composable
private fun SlimProgressSlider(
    progress: Float,
    accent: Color,
    onSeek: (Float) -> Unit,
) {
    Slider(
        value = progress.coerceIn(0f, 1f),
        onValueChange = onSeek,
        colors = SliderDefaults.colors(
            thumbColor = accent,
            activeTrackColor = accent,
            inactiveTrackColor = Color.White.copy(alpha = 0.22f),
        ),
        modifier = Modifier.fillMaxWidth().height(26.dp),
    )
}

@Composable
private fun ReChordVolumeRow(
    volumeFraction: Float,
    accent: Color,
    onVolumeChange: (Float) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            Icons.Rounded.VolumeDown,
            contentDescription = null,
            tint = accent.copy(alpha = 0.72f),
            modifier = Modifier.size(18.dp),
        )
        Slider(
            value = volumeFraction.coerceIn(0f, 1f),
            onValueChange = onVolumeChange,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.20f),
            ),
            modifier = Modifier.weight(1f).height(24.dp),
        )
        Icon(
            Icons.Rounded.VolumeUp,
            contentDescription = null,
            tint = accent.copy(alpha = 0.72f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ReChordBottomDock(
    accent: Color,
    outputDeviceLabel: String,
    onOpenLyrics: () -> Unit,
    onOpenOutput: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 42.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onOpenLyrics) {
                Icon(Icons.Rounded.FormatQuote, contentDescription = "Lyrics", tint = accent.copy(alpha = 0.85f), modifier = Modifier.size(25.dp))
            }
            IconButton(onClick = onOpenOutput) {
                Icon(Icons.Rounded.Cast, contentDescription = "Audio output", tint = accent.copy(alpha = 0.85f), modifier = Modifier.size(23.dp))
            }
            IconButton(onClick = onOpenQueue) {
                Icon(Icons.Rounded.QueueMusic, contentDescription = "Queue", tint = accent.copy(alpha = 0.85f), modifier = Modifier.size(25.dp))
            }
        }
        Text(
            text = outputDeviceLabel,
            style = MaterialTheme.typography.labelSmall,
            color = accent.copy(alpha = 0.65f),
        )
    }
}

@Composable
private fun PlayerMoreMenu(
    expanded: Boolean,
    playbackState: PlaybackUiState,
    currentSkin: PlayerSkin,
    onDismiss: () -> Unit,
    onSelectSkin: (PlayerSkin) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onImportLrc: () -> Unit,
    onShare: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        PlayerSkin.entries.forEach { option ->
            DropdownMenuItem(
                text = {
                    Text(
                        text = "Skin: ${option.label}",
                        color = if (option == currentSkin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Album, null) },
                onClick = { onDismiss(); onSelectSkin(option) },
            )
        }
        DropdownMenuItem(
            text = { Text(if (playbackState.shuffleEnabled) "Shuffle: On" else "Shuffle: Off") },
            leadingIcon = { Icon(Icons.Rounded.Shuffle, null) },
            onClick = { onDismiss(); onToggleShuffle() },
        )
        DropdownMenuItem(
            text = {
                Text(
                    when (playbackState.repeatMode) {
                        Player.REPEAT_MODE_ONE -> "Repeat: One"
                        Player.REPEAT_MODE_ALL -> "Repeat: All"
                        else -> "Repeat: Off"
                    }
                )
            },
            leadingIcon = {
                Icon(
                    if (playbackState.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    null,
                )
            },
            onClick = { onDismiss(); onCycleRepeat() },
        )
        listOf(0.75f, 1.0f, 1.25f, 1.5f).forEach { speed ->
            DropdownMenuItem(
                text = { Text("Speed ${speed}x") },
                onClick = { onDismiss(); onSetSpeed(speed) },
            )
        }
        DropdownMenuItem(
            text = { Text("Import .LRC lyrics") },
            leadingIcon = { Icon(Icons.Rounded.UploadFile, null) },
            onClick = { onDismiss(); onImportLrc() },
        )
        DropdownMenuItem(
            text = { Text("Share file") },
            leadingIcon = { Icon(Icons.Rounded.Share, null) },
            onClick = { onDismiss(); onShare() },
        )
    }
}

@Composable
private fun ReChordFullLyricsView(
    resolved: ResolvedLyrics?,
    loading: Boolean,
    activeIndex: Int,
    accentColor: Color,
    fontSizeSp: Float,
    autoScroll: Boolean,
    offsetMs: Long,
    onLineClick: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onImportLrc: () -> Unit,
    onSearchOnline: () -> Unit,
) {
    if (loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = accentColor)
        }
        return
    }

    if (resolved == null || resolved.parsed.lines.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(0.45f), modifier = Modifier.size(44.dp))
            Spacer(Modifier.height(14.dp))
            Text(
                text = "No lyrics found yet",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Import a local .LRC file or search LRCLIB for synchronized lyrics.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(0.65f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onImportLrc, shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import .LRC", color = Color.White)
                }
                OutlinedButton(onClick = onSearchOnline, shape = RoundedCornerShape(12.dp)) {
                    Text("Search LRCLIB", color = Color.White)
                }
            }
        }
        return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex, autoScroll) {
        if (autoScroll && resolved.parsed.isSynced && activeIndex >= 0) {
            listState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(resolved.parsed.lines) { idx, line ->
                val isActive = resolved.parsed.isSynced && idx == activeIndex
                val isPast = resolved.parsed.isSynced && idx < activeIndex
                val targetAlpha = when {
                    !resolved.parsed.isSynced -> 0.88f
                    isActive -> 1f
                    isPast -> 0.32f
                    else -> 0.56f
                }
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = if (isActive) (fontSizeSp + 3f).sp else fontSizeSp.sp,
                        lineHeight = if (isActive) (fontSizeSp + 9f).sp else (fontSizeSp + 6f).sp,
                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                    ),
                    color = Color.White.copy(alpha = targetAlpha),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (resolved.parsed.isSynced) onLineClick(line.timestampMs) },
                )
            }
        }

        // Subtle sync offset controls bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Source: ${resolved.source}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.55f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onAdjustOffset(-500L) }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.Remove, "-0.5s", tint = Color.White.copy(0.75f), modifier = Modifier.size(16.dp))
                }
                Text(
                    text = String.format("%+.1fs", offsetMs / 1000f),
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                )
                IconButton(onClick = { onAdjustOffset(500L) }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.Add, "+0.5s", tint = Color.White.copy(0.75f), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

private fun detectAudioOutputLabel(audioManager: AudioManager?): String {
    if (audioManager == null) return "Phone Speaker"
    val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    devices.firstOrNull {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
    }?.let { return it.productName?.toString()?.takeIf { n -> n.isNotBlank() } ?: "Bluetooth Audio" }
    devices.firstOrNull {
        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
    }?.let { return "Wired Headphones" }
    devices.firstOrNull {
        it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
    }?.let { return "USB Audio" }
    return "This Phone"
}
