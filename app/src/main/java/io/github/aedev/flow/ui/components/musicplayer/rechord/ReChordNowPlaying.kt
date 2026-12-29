/*
 * Flagship ReChord × BitChord Now Playing experience integrated directly on top of
 * Flow Nightly's real MusicPlayerViewModel, EnhancedMusicPlayerManager, LyricsHelper,
 * Queue sheet, Audio Effects / Equalizer, Sleep Timer, Cast, and Music Video switch.
 *
 * Inspired by dabestakoh/ReChord (GPL-3.0) & TeamBitChord/BitChord (GPL-3.0).
 */
package io.github.aedev.flow.ui.components.musicplayer.rechord

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.aedev.flow.data.music.model.MusicTrack
import io.github.aedev.flow.player.RepeatMode
import io.github.aedev.flow.ui.screens.music.MusicPlayerUiState
import io.github.aedev.flow.ui.screens.music.MusicPlayerViewModel
import java.util.Locale

@Composable
fun ReChordNowPlaying(
    track: MusicTrack,
    uiState: MusicPlayerUiState,
    positionState: State<Long>,
    thumbnailUrl: String?,
    config: ReChordPlayerConfig,
    isExpanded: Boolean,
    onOpenSkinPicker: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenCast: () -> Unit,
    onAddToPlaylist: () -> Unit,
    viewModel: MusicPlayerViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = rememberReChordArtworkColors(thumbnailUrl)
    val accent = palette.accent

    val reportedPosMs = positionState.value
    val durationMs = uiState.duration.coerceAtLeast(0L)
    var draggingFraction by remember { mutableStateOf<Float?>(null) }

    // Smooth monotonic lyric clock driven by frame ticks only when expanded & playing.
    val lyricClock = remember { ReChordLyricClock() }
    var smoothPosMs by remember { mutableLongStateOf(reportedPosMs) }
    LaunchedEffect(reportedPosMs, uiState.isPlaying) {
        lyricClock.sync(reportedPositionMs = reportedPosMs, playing = uiState.isPlaying)
        smoothPosMs = lyricClock.currentMs()
    }
    LaunchedEffect(isExpanded, uiState.isPlaying, uiState.syncedLyrics.size) {
        if (!isExpanded || !uiState.isPlaying || uiState.syncedLyrics.isEmpty()) return@LaunchedEffect
        while (true) {
            withInfiniteAnimationFrameNanos { nanos ->
                smoothPosMs = lyricClock.currentMs(nanos)
            }
        }
    }

    val activeLyricIndex =
        remember(uiState.syncedLyrics, smoothPosMs, uiState.lyricsSyncOffsetMs) {
            findActiveLyricIndex(uiState.syncedLyrics, smoothPosMs, uiState.lyricsSyncOffsetMs)
        }
    val activeLyricText =
        if (activeLyricIndex >= 0) {
            uiState.syncedLyrics
                .getOrNull(activeLyricIndex)
                ?.text
                .orEmpty()
        } else {
            ""
        }

    val displayProgress =
        draggingFraction
            ?: if (durationMs > 0L) (reportedPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val seekToFraction: (Float) -> Unit = { frac ->
        if (durationMs > 0L) {
            viewModel.armSeek()
            viewModel.seekTo((frac.coerceIn(0f, 1f) * durationMs).toLong())
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxVol = remember { (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1) }
    var volFraction by remember {
        mutableFloatStateOf((audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 8) / maxVol.toFloat())
    }
    val outputLabel = remember(track.videoId) { detectOutputLabel(audioManager) }
    val isDownloaded = uiState.downloadedTrackIds.contains(track.videoId)

    Box(modifier = modifier.fillMaxSize().background(Color(0xFF07080B))) {
        ReChordBackdrop(
            colors = palette,
            style = config.backdropStyle,
            trackKey = track.videoId,
        )

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
        ) {
            // Top subtle drag handle + source label + skin/more buttons
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.clickable(onClick = onOpenSkinPicker),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = "Skin", tint = accent, modifier = Modifier.size(14.dp))
                        Text(
                            text = config.skin.title,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.90f),
                        )
                    }
                }

                Box(
                    modifier =
                        Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.28f)),
                )

                IconButton(onClick = onOpenMore, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "More options", tint = Color.White.copy(alpha = 0.88f))
                }
            }

            // Signature ReChord visual stage (Default / Vinyl / Poster / Tape Deck / Speaker)
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = config.skin,
                    transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
                    label = "rcSkinStage",
                ) { skin ->
                    when (skin) {
                        ReChordSkin.VINYL ->
                            ReChordVinylStage(
                                artworkUrl = thumbnailUrl,
                                accentTint = accent,
                                finish = config.vinylFinish,
                                isPlaying = uiState.isPlaybackActive,
                                progress = displayProgress,
                                onSeekFraction = seekToFraction,
                                rpm = config.vinylRpm,
                                sheenEnabled = config.vinylSheenEnabled,
                                tonearmAutoLift = config.vinylTonearmAutoLift,
                            )

                        ReChordSkin.POSTER ->
                            Box(modifier = Modifier.fillMaxSize()) {
                                ReChordPosterArtworkArc(
                                    artworkUrl = thumbnailUrl,
                                    progress = displayProgress,
                                    accentColor = accent,
                                    onSeekFraction = seekToFraction,
                                    modifier = Modifier.fillMaxSize(),
                                    arcHeight = config.posterArcHeight,
                                )
                                Box(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.BottomCenter)
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                                                ),
                                            ).padding(vertical = 18.dp),
                                ) {
                                    ReChordPosterLyricBanner(
                                        lyricLine = activeLyricText.ifBlank { track.title },
                                        accentColor = accent,
                                        lyricScale = config.posterLyricScale,
                                    )
                                }
                            }

                        ReChordSkin.TAPE_DECK ->
                            ReChordTapeDeckStage(
                                title = track.title,
                                accentColor = accent,
                                isPlaying = uiState.isPlaybackActive,
                                progress = displayProgress,
                                shell = config.tapeShell,
                                spoolStyle = config.tapeSpoolStyle,
                            )

                        ReChordSkin.SPEAKER ->
                            ReChordSpeakerStage(
                                artworkUrl = thumbnailUrl,
                                accentColor = accent,
                                isPlaying = uiState.isPlaybackActive,
                                cone = config.speakerCone,
                                excursion = config.speakerExcursion,
                            )

                        ReChordSkin.DEFAULT, ReChordSkin.FLOW_CLASSIC -> {
                            val artScale by animateFloatAsState(
                                targetValue = if (uiState.isPlaybackActive) 1.0f else 0.88f,
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 220f),
                                label = "rcArtScale",
                            )
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .graphicsLayer {
                                                scaleX = artScale
                                                scaleY = artScale
                                            }.shadow(elevation = 24.dp, shape = RoundedCornerShape(22.dp), ambientColor = Color.Black)
                                            .clip(RoundedCornerShape(22.dp))
                                            .background(Color(0xFF15171F)),
                                ) {
                                    AsyncImage(
                                        model = thumbnailUrl,
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live single-line synced lyric strip (outside Poster mode which embeds expressive banner)
            if (config.skin != ReChordSkin.POSTER && activeLyricText.isNotBlank()) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenLyrics)
                            .padding(horizontal = 26.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = activeLyricText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent.copy(alpha = 0.94f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Controls dock
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Song title, artist, album + like / add to playlist / download
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = track.title,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val sub =
                            listOf(track.artist, track.album)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                        Text(
                            text = sub,
                            fontSize = 14.5.sp,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { viewModel.toggleLike() }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = if (uiState.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (uiState.isLiked) Color(0xFFFF375F) else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(onClick = { viewModel.downloadTrack(track) }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = if (isDownloaded) Icons.Rounded.Check else Icons.Rounded.Download,
                            contentDescription = if (isDownloaded) "Downloaded" else "Download",
                            tint = if (isDownloaded) accent else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    IconButton(onClick = onAddToPlaylist, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.PlaylistAdd,
                            contentDescription = "Add to playlist",
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                // Slim capsule seekbar (omitted in Poster mode where the curved arc IS the scrubber!)
                if (config.skin != ReChordSkin.POSTER) {
                    Column {
                        Slider(
                            value = displayProgress,
                            onValueChange = { draggingFraction = it },
                            onValueChangeFinished = {
                                draggingFraction?.let(seekToFraction)
                                draggingFraction = null
                            },
                            colors =
                                SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                                ),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val shownPos =
                                draggingFraction?.let { (it * durationMs).toLong() } ?: reportedPosMs
                            Text(
                                text = formatClock(shownPos),
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.65f),
                            )
                            Text(
                                text = "-${formatClock((durationMs - shownPos).coerceAtLeast(0L))}",
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.65f),
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(formatClock(reportedPosMs), fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.68f))
                        Text("-${formatClock((durationMs - reportedPosMs).coerceAtLeast(0L))}", fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.68f))
                    }
                }

                // Main transport row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { viewModel.toggleShuffle() }) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (uiState.shuffleEnabled) accent else Color.White.copy(alpha = 0.58f),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    IconButton(onClick = { viewModel.skipToPrevious() }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier.size(66.dp).clickable { viewModel.togglePlayPause() },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (uiState.isLoading) {
                                CircularProgressIndicator(
                                    color = Color(0xFF0A0B0F),
                                    strokeWidth = 2.6.dp,
                                    modifier = Modifier.size(26.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = if (uiState.isPlaybackActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (uiState.isPlaybackActive) "Pause" else "Play",
                                    tint = Color(0xFF0A0B0F),
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                        }
                    }
                    IconButton(onClick = { viewModel.skipToNext() }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                    IconButton(onClick = { viewModel.toggleRepeat() }) {
                        Icon(
                            imageVector = if (uiState.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat",
                            tint = if (uiState.repeatMode != RepeatMode.OFF) accent else Color.White.copy(alpha = 0.58f),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }

                // Hardware volume bar (Apple Music style)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = null, tint = Color.White.copy(alpha = 0.52f), modifier = Modifier.size(16.dp))
                    Slider(
                        value = volFraction,
                        onValueChange = { frac ->
                            volFraction = frac
                            audioManager?.setStreamVolume(
                                AudioManager.STREAM_MUSIC,
                                (frac * maxVol).toInt().coerceIn(0, maxVol),
                                0,
                            )
                        },
                        colors =
                            SliderDefaults.colors(
                                thumbColor = Color.Transparent,
                                activeTrackColor = Color.White.copy(alpha = 0.80f),
                                inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                            ),
                        modifier = Modifier.weight(1f).height(24.dp),
                    )
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = Color.White.copy(alpha = 0.52f), modifier = Modifier.size(16.dp))
                }

                // Bottom utility dock: Lyrics · EQ · Cast/Output · Sleep Timer · Queue
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onOpenLyrics, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.FormatQuote,
                            contentDescription = "Lyrics",
                            tint = if (uiState.syncedLyrics.isNotEmpty() || !uiState.lyrics.isNullOrBlank()) accent else Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(onClick = onOpenEqualizer, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Equalizer,
                            contentDescription = "Equalizer",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier.clickable(onClick = onOpenCast),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.Cast, contentDescription = "Output", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(14.dp))
                            Text(
                                text = outputLabel,
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.80f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(onClick = onOpenSleepTimer, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = "Sleep timer",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onOpenQueue, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Queue",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatClock(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val m = totalSec / 60
    val s = totalSec % 60
    return String.format(Locale.US, "%d:%02d", m, s)
}

private fun detectOutputLabel(audioManager: AudioManager?): String {
    if (audioManager == null) return "Phone"
    val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    devices
        .firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }?.let { return it.productName?.toString()?.takeIf { n -> n.isNotBlank() }?.take(14) ?: "Bluetooth" }
    devices
        .firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }?.let { return "Headphones" }
    devices
        .firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }?.let { return "USB Audio" }
    return "Speaker"
}
