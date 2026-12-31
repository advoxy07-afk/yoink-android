/*
 * Authentic BitChord Now Playing screen (edge-to-edge full-bleed artwork dissolving
 * into BitChord's dynamic artwork mesh backdrop, single-line word-synced lyric strip,
 * slim capsule scrubber, solid transport row, hardware volume slider, and action dock)
 * wired directly to Yoink's unified Media3MusicService / MusicPlayerViewModel.
 *
 * Adapted from BitChord (https://github.com/TeamBitChord/BitChord) — GPL-3.0 License.
 */
package com.music.bitchord.ui.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import coil3.compose.AsyncImage
import com.music.bitchord.ui.graphics.FADE_CURVE_STOPS
import com.music.bitchord.ui.graphics.smootherStep
import com.music.bitchord.ui.icons.BitChordIcons
import io.github.aedev.flow.R
import io.github.aedev.flow.data.lyrics.LyricsEntry
import io.github.aedev.flow.data.music.model.MusicTrack
import io.github.aedev.flow.data.sources.SourceResolver
import io.github.aedev.flow.player.EnhancedMusicPlayerManager
import io.github.aedev.flow.player.RepeatMode
import io.github.aedev.flow.player.audio.fidelity.AudioFidelityEvaluator
import io.github.aedev.flow.player.audio.fidelity.AudioFidelityReport
import io.github.aedev.flow.service.MusicOffloadState
import io.github.aedev.flow.ui.components.musicplayer.rechord.ReChordLyricClock
import io.github.aedev.flow.ui.components.musicplayer.rechord.ReChordPrefs
import io.github.aedev.flow.ui.components.musicplayer.rechord.ReChordSkin
import io.github.aedev.flow.ui.components.musicplayer.rechord.findActiveLyricIndex
import io.github.aedev.flow.ui.screens.music.MusicPlayerUiState
import kotlin.math.roundToInt

/**
 * Exact smootherstep DstIn vertical fade at the bottom of BitChord's full-bleed hero artwork.
 */
internal fun Modifier.bitChordArtworkBottomFade(fraction: Float = 0.28f): Modifier =
    this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(
                brush =
                    Brush.verticalGradient(
                        colorStops =
                            Array(FADE_CURVE_STOPS + 1) { i ->
                                val t = i / FADE_CURVE_STOPS.toFloat()
                                t to Color.Black.copy(alpha = 1f - smootherStep(t))
                            },
                        startY = size.height * (1f - fraction),
                        endY = size.height,
                    ),
                blendMode = BlendMode.DstIn,
            )
        }

@Composable
fun BitChordNowPlayingScreen(
    track: MusicTrack,
    uiState: MusicPlayerUiState,
    positionState: State<Long>,
    isActive: Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onArmSeek: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleLike: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenOutput: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSkins: () -> Unit,
    onOpenArtist: () -> Unit,
    onToggleTranslation: (Boolean) -> Unit,
    onToggleRomanization: (Boolean) -> Unit,
    onEnsureLyricsLoaded: () -> Unit,
    onOpenLyricsSources: () -> Unit,
    onAdjustOffsetMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(context) {
        com.music.bitchord.ui.settings.BitChordMusicPrefs.ensureLoaded(context)
    }
    val musicPrefs by com.music.bitchord.ui.settings.BitChordMusicPrefs.settings.collectAsState()
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showQualityDialog by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(view, musicPrefs.keepScreenOnPlayer, isActive, showLyrics) {
        val prev = view.keepScreenOn
        if (isActive && !showLyrics && musicPrefs.keepScreenOnPlayer) {
            view.keepScreenOn = true
        }
        onDispose {
            view.keepScreenOn = prev
        }
    }

    val activeTrack = uiState.currentTrack ?: track
    val artUrl = activeTrack.highResThumbnailUrl
    val mesh = rememberBitChordArtworkMesh(artUrl)

    // Live Media3 audio format & honest signal-path inspection
    val livePlayer by EnhancedMusicPlayerManager.playerInstance.collectAsState()
    val resolvedSource by remember(context) { SourceResolver.getInstance(context).lastResolved }.collectAsState()
    var trackFormatTick by remember { mutableIntStateOf(0) }
    DisposableEffect(livePlayer) {
        val p = livePlayer ?: return@DisposableEffect onDispose { }
        val listener =
            object : Player.Listener {
                override fun onTracksChanged(tracks: Tracks) {
                    trackFormatTick++
                }

                override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
                    trackFormatTick++
                }
            }
        p.addListener(listener)
        onDispose { p.removeListener(listener) }
    }
    val eqRepository =
        remember(context) {
            runCatching {
                dagger.hilt.android.EntryPointAccessors
                    .fromApplication(
                        context.applicationContext,
                        BitChordFidelityEntryPoint::class.java,
                    ).equalizerRepository()
            }.getOrNull()
        }
    val eqActive by (eqRepository?.needsProcessing ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    val activeReplayGainDb by io.github.aedev.flow.player.audio.fidelity.ReplayGainStore.activeGainDb.collectAsState()
    val fidelityReport: AudioFidelityReport =
        remember(livePlayer, activeTrack.videoId, resolvedSource, trackFormatTick, eqActive, activeReplayGainDb, isActive) {
            val params = livePlayer?.playbackParameters
            val speedChanged =
                if (params != null) {
                    MusicOffloadState.changesPlayback(params.speed, params.pitch)
                } else {
                    false
                }
            val srcName = resolvedSource?.sourceName?.takeIf { it.isNotBlank() } ?: "YouTube Music"
            AudioFidelityEvaluator.evaluate(
                AudioFidelityEvaluator.buildSnapshotFromAndroid(
                    context = context,
                    player = livePlayer,
                    sourceName = srcName,
                    eqOrDspActive = eqActive,
                    playbackSpeedChanged = speedChanged,
                    offloadAllowed = false,
                    fallbackSampleRateHz = resolvedSource?.sampleRateHz ?: 0,
                    fallbackBitDepth = resolvedSource?.bitDepth ?: 0,
                    fallbackBitrateKbps = resolvedSource?.bitrateKbps ?: 0,
                    replayGainDb = activeReplayGainDb,
                ),
            )
        }

    // Smooth 60fps monotonic playhead for buttery word-by-word lyric sweep
    val lyricClock = remember(activeTrack.videoId) { ReChordLyricClock() }
    val livePosState = remember(activeTrack.videoId) { mutableLongStateOf(positionState.value) }
    LaunchedEffect(activeTrack.videoId, uiState.isPlaybackActive, isActive) {
        if (!isActive) return@LaunchedEffect
        while (true) {
            val now = System.nanoTime()
            lyricClock.sync(
                reportedPositionMs = positionState.value,
                playing = uiState.isPlaybackActive,
                nowNanos = now,
            )
            livePosState.longValue = lyricClock.currentMs(now)
            androidx.compose.runtime.withFrameNanos { }
        }
    }

    // Track scrubbing state
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val durationMs = uiState.duration.coerceAtLeast(activeTrack.duration * 1000L).coerceAtLeast(0L)
    val livePosMs = livePosState.longValue
    val displayedPosMs = if (isScrubbing && durationMs > 0L) (scrubFraction * durationMs).toLong() else livePosMs
    val progress =
        if (isScrubbing) {
            scrubFraction
        } else if (durationMs > 0L) {
            (livePosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    // Real hardware music stream volume
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var maxVolume by remember { mutableIntStateOf(audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)) }
    var volumeFraction by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat())
    }
    var draggingVolume by remember { mutableStateOf(false) }
    LaunchedEffect(isActive, draggingVolume) {
        if (!isActive || draggingVolume) return@LaunchedEffect
        maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        volumeFraction = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
    }
    val outputName = rememberActiveOutputName(context, isActive)

    // Pre-ensure lyrics loaded and apply default translation/romanization preferences ONCE per track
    var defaultsAppliedForTrack by remember(activeTrack.videoId) { mutableStateOf(false) }
    LaunchedEffect(activeTrack.videoId, isActive) {
        if (isActive) {
            if (uiState.syncedLyrics.isEmpty() && uiState.lyrics.isNullOrBlank()) {
                onEnsureLyricsLoaded()
            }
            if (!defaultsAppliedForTrack) {
                defaultsAppliedForTrack = true
                if (musicPrefs.lyricsDefaultTranslation && !uiState.lyricsShowTranslation) {
                    onToggleTranslation(true)
                }
                if (musicPrefs.lyricsDefaultRomanization && !uiState.lyricsShowRomanization) {
                    onToggleRomanization(true)
                }
            }
        }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val hasTranslation = remember(uiState.syncedLyrics) { uiState.syncedLyrics.any { !it.translation.isNullOrBlank() } }
    val hasRomanization = remember(uiState.syncedLyrics) { uiState.syncedLyrics.any { !it.romanization.isNullOrBlank() } }

    Box(modifier = modifier.fillMaxSize().background(Color(0xFF0A0A0D))) {
        // Dynamic BitChord blurred artwork backdrop (single pre-blurred layer!)
        BitChordArtworkBackdrop(
            mesh = mesh,
            darkScrimAlpha = if (showLyrics) musicPrefs.lyricsBackdropDimAlpha else musicPrefs.backdropDimAlpha,
            useFullBlur = !musicPrefs.reduceDynamicBlur,
        )

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top area transitions fluidly between Full-Bleed Artwork Mode and Synced Lyrics Mode
            AnimatedContent(
                targetState = showLyrics,
                transitionSpec = {
                    (fadeIn(tween(300, easing = FastOutSlowInEasing)) + slideInVertically(tween(320)) { if (targetState) it / 16 else -it / 16 }) togetherWith
                        (fadeOut(tween(220)) + slideOutVertically(tween(240)) { if (targetState) -it / 16 else it / 16 })
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "bitChordPlayerMode",
            ) { lyricsOpen ->
                if (!lyricsOpen) {
                    // SCREEN 2: Edge-to-edge top artwork fading seamlessly into blurred backdrop
                    Column(modifier = Modifier.fillMaxSize()) {
                        BoxWithConstraints(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) {
                            val artHeight = minOf(maxHeight, maxWidth * 1.12f)
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .height(artHeight)
                                        .align(Alignment.TopCenter),
                            ) {
                                AsyncImage(
                                    model = artUrl,
                                    contentDescription = activeTrack.title,
                                    contentScale = ContentScale.Crop,
                                    modifier =
                                        Modifier
                                            .fillMaxSize()
                                            .bitChordArtworkBottomFade(fraction = 0.30f),
                                )
                                // Subtle top drag handle pill (matches Screenshot 2)
                                Box(
                                    modifier =
                                        Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = statusBarTop + 10.dp)
                                            .width(38.dp)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.42f)),
                                )
                            }
                            // Subtle fade hint above track row when artwork is shorter than slot
                            if (maxHeight > artHeight) {
                                Box(
                                    modifier =
                                        Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .height((maxHeight - artHeight).coerceAtLeast(1.dp)),
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        // Track title + Artist + Star + More row (exact Screenshot 2 proportions)
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = onOpenArtist,
                                        ),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    if (activeTrack.isExplicit == true) {
                                        BitChordExplicitBadge(tint = Color.White.copy(alpha = 0.72f))
                                    }
                                    Text(
                                        text = activeTrack.title,
                                        color = Color.White,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.25).sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = activeTrack.artist,
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            // Hollow / filled Star favorite icon (exact BitChord Star!)
                            Box(
                                modifier =
                                    Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleLike()
                                        },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (uiState.isLiked) BitChordIcons.StarFilled else BitChordIcons.Star,
                                    contentDescription = if (uiState.isLiked) "Remove favorite" else "Favorite",
                                    tint = if (uiState.isLiked) BitChordTokens.YoinkLavender else Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.size(23.dp),
                                )
                            }
                            Spacer(Modifier.width(2.dp))
                            // More (...) menu button
                            Box(
                                modifier =
                                    Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onOpenMore),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreHoriz,
                                    contentDescription = "More options",
                                    tint = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.size(25.dp),
                                )
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        // Single-line live word-synced lyric preview strip with '>' chevron
                        if (musicPrefs.lyricsShowPreviewStrip) {
                            BitChordCurrentLyricStrip(
                                lines = uiState.syncedLyrics,
                                plainLyrics = uiState.lyrics,
                                positionMs = livePosMs + uiState.lyricsSyncOffsetMs,
                                wordByWord = musicPrefs.lyricsWordByWord,
                                smoothSweep = musicPrefs.lyricsSmoothSweep,
                                isLoading = uiState.isLyricsLoading,
                                onClick = { showLyrics = true },
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                        }

                        Spacer(Modifier.height(2.dp))
                    }
                } else {
                    // SCREEN 3: Full BitChord Synchronized Lyrics View
                    BitChordLyricsPanel(
                        track = activeTrack,
                        artUrl = artUrl,
                        lines = uiState.syncedLyrics,
                        plainLyrics = uiState.lyrics,
                        providerName = uiState.lyricsProviderName,
                        positionProvider = { livePosState.longValue },
                        syncOffsetMs = uiState.lyricsSyncOffsetMs,
                        isPlaying = uiState.isPlaybackActive,
                        isLoading = uiState.isLyricsLoading,
                        isLiked = uiState.isLiked,
                        showTranslation = uiState.lyricsShowTranslation,
                        showRomanization = uiState.lyricsShowRomanization,
                        hasTranslation = hasTranslation,
                        hasRomanization = hasRomanization,
                        statusBarTop = statusBarTop,
                        musicSettings = musicPrefs,
                        onCollapse = { showLyrics = false },
                        onToggleLike = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleLike()
                        },
                        onOpenMore = onOpenMore,
                        onSeekToLine = { targetMs ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onArmSeek()
                            onSeekTo((targetMs - uiState.lyricsSyncOffsetMs).coerceAtLeast(0L))
                        },
                        onToggleTranslation = { onToggleTranslation(!uiState.lyricsShowTranslation) },
                        onToggleRomanization = { onToggleRomanization(!uiState.lyricsShowRomanization) },
                        onOpenSources = onOpenLyricsSources,
                        onAdjustOffsetMs = onAdjustOffsetMs,
                    )
                }
            }

            // SHARED BOTTOM DECK (identical across Screenshot 2 & Screenshot 3!)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = navBarBottom + 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Scrubber + elapsed / remaining times
                BitChordThinSlider(
                    value = progress,
                    loading = uiState.isLoading || (uiState.isBuffering && !uiState.isPlaying),
                    onValueChange = { frac ->
                        if (!isScrubbing) onArmSeek()
                        isScrubbing = true
                        scrubFraction = frac
                    },
                    onValueChangeFinished = {
                        if (durationMs > 0L) {
                            onSeekTo((scrubFraction * durationMs).toLong().coerceIn(0L, durationMs))
                        }
                        isScrubbing = false
                    },
                    idleHeight = 6.dp,
                    activeHeight = 10.dp,
                    activeColor = Color.White.copy(alpha = 0.88f),
                    inactiveColor = Color.White.copy(alpha = 0.24f),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().offset(y = (-6).dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatBitChordTime(displayedPosMs),
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = formatBitChordRemaining(displayedPosMs, durationMs),
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Spacer(Modifier.height(if (showLyrics) 14.dp else 22.dp))

                // Solid Apple Music / BitChord Transport Row (exact bc_player_* vectors!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BitChordTransportButton(
                        drawableRes = R.drawable.bc_player_previous,
                        contentDescription = "Previous",
                        iconSize = 36.dp,
                        touchSize = 58.dp,
                        scaleY = 0.86f,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPrevious()
                        },
                    )
                    if (uiState.isLoading) {
                        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    } else {
                        BitChordTransportButton(
                            drawableRes = if (uiState.isPlaybackActive) R.drawable.bc_player_pause else R.drawable.bc_player_play,
                            contentDescription = if (uiState.isPlaybackActive) "Pause" else "Play",
                            iconSize = 46.dp,
                            touchSize = 72.dp,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPlayPause()
                            },
                        )
                    }
                    BitChordTransportButton(
                        drawableRes = R.drawable.bc_player_next,
                        contentDescription = "Next",
                        iconSize = 36.dp,
                        touchSize = 58.dp,
                        scaleY = 0.86f,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNext()
                        },
                    )
                }

                Spacer(Modifier.height(if (showLyrics) 16.dp else 24.dp))

                // Hardware Volume Slider row
                if (musicPrefs.showVolumeSlider) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeDown,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.62f),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        BitChordThinSlider(
                            value = volumeFraction,
                            onValueChange = { frac ->
                                draggingVolume = true
                                volumeFraction = frac
                                val target = (frac * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                            },
                            onValueChangeFinished = { draggingVolume = false },
                            idleHeight = 5.5.dp,
                            activeHeight = 9.dp,
                            activeColor = Color.White.copy(alpha = 0.88f),
                            inactiveColor = Color.White.copy(alpha = 0.24f),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.62f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // Bottom Action Dock: Lyrics quote bubble | Joined Output/Skins pill | Queue+Badge
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Lyrics button (highlighted solid white rounded square when active — exact Screenshot 3!)
                    val lyricsBg by animateFloatAsState(
                        targetValue = if (showLyrics) 1f else 0f,
                        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                        label = "lyricsToggleBg",
                    )
                    Box(
                        modifier =
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color.White.copy(alpha = 0.90f * lyricsBg))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showLyrics = !showLyrics
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = BitChordIcons.LyricsQuote,
                            contentDescription = if (showLyrics) "Close lyrics" else "Open lyrics",
                            tint = if (showLyrics) Color(0xFF1A1A1F) else Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(23.dp),
                        )
                    }

                    // Joined frosted center pill: Audio Output / Cast | Skins / Equalizer
                    Row(
                        modifier =
                            Modifier
                                .height(42.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .width(62.dp)
                                    .height(42.dp)
                                    .clickable(onClick = onOpenOutput),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = BitChordIcons.AirPlay,
                                contentDescription = "Audio output",
                                tint = Color.White.copy(alpha = 0.92f),
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Box(
                            modifier =
                                Modifier
                                    .width(0.75.dp)
                                    .height(22.dp)
                                    .background(Color.White.copy(alpha = 0.16f)),
                        )
                        Box(
                            modifier =
                                Modifier
                                    .width(62.dp)
                                    .height(42.dp)
                                    .clickable(onClick = onOpenSkins),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "Player skins & style",
                                tint = Color.White.copy(alpha = 0.92f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    // Queue button with Repeat/Shuffle/Autoplay corner badge
                    Box(
                        modifier =
                            Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onOpenQueue),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = BitChordIcons.Queue,
                            contentDescription = "Up next queue",
                            tint = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.size(23.dp),
                        )
                        val badgeIcon =
                            when {
                                uiState.repeatMode == RepeatMode.ONE -> BitChordIcons.QueueRepeatOne
                                uiState.shuffleEnabled -> BitChordIcons.QueueShuffle
                                uiState.repeatMode == RepeatMode.ALL -> BitChordIcons.QueueRepeat
                                uiState.endlessRadioEnabled -> BitChordIcons.Infinity
                                else -> null
                            }
                        if (badgeIcon != null) {
                            Icon(
                                imageVector = badgeIcon,
                                contentDescription = null,
                                tint = if (uiState.shuffleEnabled || uiState.repeatMode != RepeatMode.OFF) BitChordTokens.YoinkLavender else Color.White.copy(alpha = 0.72f),
                                modifier =
                                    Modifier
                                        .align(Alignment.BottomEnd)
                                        .offset(x = (-3).dp, y = (-5).dp)
                                        .size(12.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Real device output caption + honest delivered audio quality badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = outputName,
                        color = Color.White.copy(alpha = 0.56f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.clickable(onClick = onOpenOutput),
                    )
                    if (musicPrefs.showAudioFidelityBadge && fidelityReport.badgeLabel != "Detecting…") {
                        val badgeAccent =
                            if (fidelityReport.tier.isLossless) Color(0xFF94E2D5) else Color.White.copy(alpha = 0.78f)
                        Box(
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(badgeAccent.copy(alpha = if (fidelityReport.tier.isLossless) 0.16f else 0.10f))
                                    .border(
                                        0.5.dp,
                                        badgeAccent.copy(alpha = if (fidelityReport.tier.isLossless) 0.42f else 0.18f),
                                        RoundedCornerShape(6.dp),
                                    ).clickable { showQualityDialog = true }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = fidelityReport.badgeLabel,
                                color = badgeAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        if (showQualityDialog) {
            BitChordQualityDialog(
                report = fidelityReport,
                onOpenEqualizer = onOpenEqualizer,
                onDismiss = { showQualityDialog = false },
            )
        }
    }
}

@dagger.hilt.EntryPoint
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
interface BitChordFidelityEntryPoint {
    fun equalizerRepository(): io.github.aedev.flow.data.audio.eq.EqualizerRepository
}

@Composable
private fun BitChordTransportButton(
    drawableRes: Int,
    contentDescription: String,
    iconSize: Dp,
    touchSize: Dp,
    scaleY: Float = 1f,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(touchSize)
                .clip(CircleShape)
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(drawableRes),
            contentDescription = contentDescription,
            tint = Color.White,
            modifier =
                Modifier
                    .size(iconSize)
                    .graphicsLayer { this.scaleY = scaleY },
        )
    }
}

@Composable
private fun BitChordCurrentLyricStrip(
    lines: List<LyricsEntry>,
    plainLyrics: String?,
    positionMs: Long,
    wordByWord: Boolean,
    smoothSweep: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeIdx = remember(lines, positionMs) { findActiveLyricIndex(lines, positionMs, 0L) }
    val activeEntry = lines.getOrNull(activeIdx)
    val previewAnnotated =
        remember(activeEntry, plainLyrics, isLoading, positionMs, wordByWord, smoothSweep) {
            when {
                activeEntry != null && activeEntry.text.isNotBlank() -> {
                    val words = activeEntry.words
                    if (wordByWord && !words.isNullOrEmpty()) {
                        val dim = Color.White.copy(alpha = 0.42f)
                        buildAnnotatedString {
                            words.forEachIndexed { i, w ->
                                val frac =
                                    if (smoothSweep) {
                                        BitChordLyricsSync.wordFillFraction(positionMs, w.startTime, w.endTime)
                                    } else {
                                        if (positionMs >= w.startTime) 1f else 0f
                                    }
                                val litColor = lerp(dim, Color.White, smootherStep(frac))
                                withStyle(
                                    SpanStyle(
                                        color = litColor,
                                        fontWeight = if (frac >= 0.45f) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                ) {
                                    append(w.text)
                                }
                                if (i < words.lastIndex && !w.text.endsWith(" ")) append(" ")
                            }
                        }
                    } else {
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = Color.White.copy(alpha = 0.88f), fontWeight = FontWeight.Medium)) {
                                append(activeEntry.text)
                            }
                        }
                    }
                }
                lines.isNotEmpty() -> {
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.55f), fontWeight = FontWeight.Medium)) {
                            append("•••")
                        }
                    }
                }
                !plainLyrics.isNullOrBlank() -> {
                    val first = plainLyrics.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.78f), fontWeight = FontWeight.Medium)) {
                            append(first)
                        }
                    }
                }
                isLoading -> {
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.42f))) {
                            append("Loading lyrics…")
                        }
                    }
                }
                else -> {
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.45f))) {
                            append("Tap for lyrics")
                        }
                    }
                }
            }
        }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = previewAnnotated,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = BitChordIcons.ChevronRight,
            contentDescription = "Open lyrics",
            tint = Color.White.copy(alpha = 0.48f),
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun rememberActiveOutputName(context: Context, active: Boolean): String {
    var name by remember { mutableStateOf(Build.MODEL ?: "This Phone") }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return@LaunchedEffect
        val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val external =
            devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET
            }
        name =
            external?.productName?.toString()?.takeIf { it.isNotBlank() }
                ?: "${Build.MODEL}'s Phone".takeIf { Build.MODEL.isNotBlank() }
                ?: "This Phone"
    }
    DisposableEffect(Unit) { onDispose { } }
    return name
}
