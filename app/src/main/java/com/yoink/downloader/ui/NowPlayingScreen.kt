package com.yoink.downloader.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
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
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.yoink.downloader.core.Formatters
import com.yoink.downloader.data.settings.YoinkSettings
import com.yoink.downloader.designsystem.YoinkArtwork
import com.yoink.downloader.designsystem.YoinkColors
import com.yoink.downloader.designsystem.YoinkPill
import com.yoink.downloader.lyrics.LyricsRepository
import com.yoink.downloader.lyrics.ResolvedLyrics
import com.yoink.downloader.playback.PlaybackUiState
import com.yoink.downloader.storage.StorageHelper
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
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val item = playbackState.currentItem ?: return

    var lyricsMode by remember { mutableStateOf(settings.defaultLyricsMode) }
    var resolvedLyrics by remember(item.id) { mutableStateOf<ResolvedLyrics?>(null) }
    var lyricsLoading by remember(item.id) { mutableStateOf(false) }
    var userOffsetMs by remember(item.id) { mutableLongStateOf(settings.lyricsOffsetMs) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var manualScrollActive by remember { mutableStateOf(false) }

    val lrcPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (!text.isNullOrBlank()) {
                    resolvedLyrics = lyricsRepository.importLyricsText(item.id, text, "imported")
                    userOffsetMs = 0L
                }
            }
        }
    }

    LaunchedEffect(item.id, settings.lyricsEnabled, settings.autoLyricsSearch) {
        if (!settings.lyricsEnabled) {
            resolvedLyrics = null
            return@LaunchedEffect
        }
        lyricsLoading = true
        val loaded = lyricsRepository.loadLyrics(item, autoSearchOnline = settings.autoLyricsSearch)
        resolvedLyrics = loaded
        userOffsetMs = loaded?.userOffsetMs ?: settings.lyricsOffsetMs
        lyricsLoading = false
    }

    val bgTint = if (settings.artworkBackgroundEffects) {
        playbackState.artworkAccentColor.copy(alpha = 0.58f)
    } else {
        MaterialTheme.colorScheme.background
    }

    val artworkScale by animateFloatAsState(
        targetValue = if (playbackState.isPlaying) 1.0f else 0.91f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f),
        label = "artworkScale",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(bgTint, Color(0xFF0A0B10), Color(0xFF08090D))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimize player",
                        tint = YoinkColors.TextPrimary,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (lyricsMode) "LYRICS" else "NOW PLAYING",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                        color = YoinkColors.TextSecondary,
                    )
                    resolvedLyrics?.takeIf { lyricsMode }?.let {
                        Text(
                            text = "${it.source.uppercase()}${if (it.parsed.isSynced) " · SYNCED" else " · PLAIN"}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Box {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(
                            Icons.Rounded.MoreHoriz,
                            contentDescription = "More options",
                            tint = YoinkColors.TextPrimary,
                        )
                    }
                    DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Import .LRC / lyrics file") },
                            leadingIcon = { Icon(Icons.Rounded.UploadFile, null) },
                            onClick = {
                                showMoreMenu = false
                                lrcPicker.launch(arrayOf("text/*", "application/octet-stream"))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Search lyrics online") },
                            leadingIcon = { Icon(Icons.Rounded.Lyrics, null) },
                            onClick = {
                                showMoreMenu = false
                                lyricsMode = true
                                scope.launch {
                                    lyricsLoading = true
                                    resolvedLyrics = lyricsRepository.loadLyrics(item, autoSearchOnline = true, forceOnlineRefresh = true)
                                    lyricsLoading = false
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Speed (${playbackState.playbackSpeed}x)") },
                            onClick = {
                                showMoreMenu = false
                                showSpeedMenu = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Share file") },
                            leadingIcon = { Icon(Icons.Rounded.Share, null) },
                            onClick = {
                                showMoreMenu = false
                                item.filePath?.let { path ->
                                    StorageHelper.createShareFileIntent(context, path)?.let {
                                        runCatching { context.startActivity(Intent.createChooser(it, "Share")) }
                                    }
                                }
                            },
                        )
                    }
                    DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                            DropdownMenuItem(
                                text = { Text("${spd}x") },
                                onClick = {
                                    showSpeedMenu = false
                                    onSetSpeed(spd)
                                },
                            )
                        }
                    }
                }
            }

            // Center animated area: Artwork Mode <-> Synchronized Lyrics Mode
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = lyricsMode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "playerModeSwitch",
                ) { showLyrics ->
                    if (!showLyrics) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            YoinkArtwork(
                                url = item.thumbnailUrl,
                                contentDescription = item.title,
                                isAudio = true,
                                cornerRadius = 22.dp,
                                modifier = Modifier
                                    .fillMaxWidth(0.88f)
                                    .aspectRatio(1f)
                                    .scale(artworkScale),
                            )
                        }
                    } else {
                        SyncedLyricsView(
                            lyrics = resolvedLyrics,
                            isLoading = lyricsLoading,
                            positionMs = playbackState.positionMs,
                            userOffsetMs = userOffsetMs,
                            fontSizeSp = settings.lyricsFontSizeSp,
                            autoScroll = settings.lyricsAutoScroll && !manualScrollActive,
                            onLineTap = { ts -> onSeekTo(ts) },
                            onAdjustOffset = { delta ->
                                val next = userOffsetMs + delta
                                userOffsetMs = next
                                scope.launch { lyricsRepository.saveOffset(item.id, next) }
                            },
                            onImportClick = {
                                lrcPicker.launch(arrayOf("text/*", "application/octet-stream"))
                            },
                            onRetrySearch = {
                                scope.launch {
                                    lyricsLoading = true
                                    resolvedLyrics = lyricsRepository.loadLyrics(item, autoSearchOnline = true, forceOnlineRefresh = true)
                                    lyricsLoading = false
                                }
                            },
                            onUserScrollChanged = { manualScrollActive = it },
                        )
                    }
                }
            }

            // Track info + Favorite
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = YoinkColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.creator,
                            style = MaterialTheme.typography.bodyLarge,
                            color = YoinkColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { onToggleFavorite(item.id, !item.isFavorite) }) {
                        Icon(
                            imageVector = if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (item.isFavorite) MaterialTheme.colorScheme.primary else YoinkColors.TextSecondary,
                        )
                    }
                }

                // Seek bar
                Column {
                    Slider(
                        value = playbackState.progress,
                        onValueChange = { frac ->
                            if (playbackState.durationMs > 0L) {
                                onSeekTo((frac * playbackState.durationMs).toLong())
                            }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = YoinkColors.TextPrimary,
                            activeTrackColor = YoinkColors.TextPrimary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = Formatters.formatDuration((playbackState.positionMs / 1000L).toInt()),
                            style = MaterialTheme.typography.labelSmall,
                            color = YoinkColors.TextSecondary,
                        )
                        Text(
                            text = Formatters.formatDuration((playbackState.durationMs / 1000L).toInt()),
                            style = MaterialTheme.typography.labelSmall,
                            color = YoinkColors.TextSecondary,
                        )
                    }
                }

                // Transport controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onToggleShuffle) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (playbackState.shuffleEnabled) MaterialTheme.colorScheme.primary else YoinkColors.TextSecondary,
                        )
                    }
                    IconButton(onClick = onPrevious, modifier = Modifier.size(52.dp)) {
                        Icon(
                            Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = YoinkColors.TextPrimary,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    Surface(
                        onClick = onTogglePlayPause,
                        shape = CircleShape,
                        color = YoinkColors.TextPrimary,
                        modifier = Modifier.size(68.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                tint = Color(0xFF08090D),
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
                        Icon(
                            Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = YoinkColors.TextPrimary,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    IconButton(onClick = onCycleRepeat) {
                        Icon(
                            imageVector = if (playbackState.repeatMode == Player.REPEAT_MODE_ONE) {
                                Icons.Rounded.RepeatOne
                            } else {
                                Icons.Rounded.Repeat
                            },
                            contentDescription = "Repeat",
                            tint = if (playbackState.repeatMode != Player.REPEAT_MODE_OFF) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                YoinkColors.TextSecondary
                            },
                        )
                    }
                }

                // Bottom utility bar: Lyrics, Audio Output, Queue
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { lyricsMode = !lyricsMode }) {
                        Icon(
                            Icons.Rounded.Lyrics,
                            contentDescription = "Toggle lyrics",
                            tint = if (lyricsMode) MaterialTheme.colorScheme.primary else YoinkColors.TextSecondary,
                        )
                    }
                    IconButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                            }
                        }
                    ) {
                        Icon(
                            Icons.Rounded.SpeakerGroup,
                            contentDescription = "Audio output",
                            tint = YoinkColors.TextSecondary,
                        )
                    }
                    IconButton(onClick = onOpenQueue) {
                        Icon(
                            Icons.Rounded.QueueMusic,
                            contentDescription = "Queue",
                            tint = YoinkColors.TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricsView(
    lyrics: ResolvedLyrics?,
    isLoading: Boolean,
    positionMs: Long,
    userOffsetMs: Long,
    fontSizeSp: Float,
    autoScroll: Boolean,
    onLineTap: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onImportClick: () -> Unit,
    onRetrySearch: () -> Unit,
    onUserScrollChanged: (Boolean) -> Unit,
) {
    val listState = rememberLazyListState()

    if (isLoading) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Text("Finding lyrics...", style = MaterialTheme.typography.bodyMedium, color = YoinkColors.TextSecondary)
        }
        return
    }

    if (lyrics == null || lyrics.parsed.lines.isEmpty()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            Icon(Icons.Rounded.MusicNote, null, tint = YoinkColors.TextMuted, modifier = Modifier.size(40.dp))
            Text(
                text = "No lyrics found",
                style = MaterialTheme.typography.titleMedium,
                color = YoinkColors.TextPrimary,
            )
            Text(
                text = "Import a local .LRC or text file, or retry online lookup.",
                style = MaterialTheme.typography.bodyMedium,
                color = YoinkColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onImportClick, shape = RoundedCornerShape(12.dp)) {
                    Text("Import .LRC")
                }
                OutlinedButton(onClick = onRetrySearch, shape = RoundedCornerShape(12.dp)) {
                    Text("Search")
                }
            }
        }
        return
    }

    val activeIdx = lyrics.parsed.activeIndex(positionMs, userOffsetMs)

    LaunchedEffect(activeIdx, autoScroll) {
        if (autoScroll && lyrics.parsed.isSynced && activeIdx >= 0) {
            runCatching {
                listState.animateScrollToItem(index = (activeIdx - 2).coerceAtLeast(0))
            }
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            onUserScrollChanged(true)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(vertical = 48.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(lyrics.parsed.lines) { idx, line ->
                val isActive = lyrics.parsed.isSynced && idx == activeIdx
                val isPast = lyrics.parsed.isSynced && activeIdx >= 0 && idx < activeIdx
                val textColor = when {
                    !lyrics.parsed.isSynced -> YoinkColors.TextPrimary.copy(alpha = 0.88f)
                    isActive -> YoinkColors.TextPrimary
                    isPast -> YoinkColors.TextPrimary.copy(alpha = 0.34f)
                    else -> YoinkColors.TextPrimary.copy(alpha = 0.52f)
                }
                Text(
                    text = line.text,
                    fontSize = if (isActive) (fontSizeSp + 3f).sp else fontSizeSp.sp,
                    lineHeight = if (isActive) (fontSizeSp + 10f).sp else (fontSizeSp + 7f).sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    color = textColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = lyrics.parsed.isSynced) {
                            onUserScrollChanged(false)
                            onLineTap((line.timestampMs - userOffsetMs).coerceAtLeast(0L))
                        }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                )
            }
        }

        // Sync offset micro-controls
        if (lyrics.parsed.isSynced) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onAdjustOffset(-500L) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Delay lyrics", tint = YoinkColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = "Sync ${if (userOffsetMs >= 0) "+" else ""}${userOffsetMs / 1000.0}s",
                        style = MaterialTheme.typography.labelSmall,
                        color = YoinkColors.TextSecondary,
                    )
                    IconButton(onClick = { onAdjustOffset(500L) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = "Advance lyrics", tint = YoinkColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
                if (!autoScroll) {
                    YoinkPill(
                        text = "Sync",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.clickable { onUserScrollChanged(false) },
                    )
                }
            }
        }
    }
}
