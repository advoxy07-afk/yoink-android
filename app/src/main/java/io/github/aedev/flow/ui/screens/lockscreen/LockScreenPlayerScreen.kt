package io.github.aedev.flow.ui.screens.lockscreen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import coil3.compose.AsyncImage
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.player.BitChordArtworkMesh
import com.music.bitchord.ui.player.BitChordThinSlider
import com.music.bitchord.ui.player.formatBitChordRemaining
import com.music.bitchord.ui.player.formatBitChordTime
import com.music.bitchord.ui.player.rememberBitChordArtworkMesh
import io.github.aedev.flow.R
import io.github.aedev.flow.data.music.model.MusicTrack
import io.github.aedev.flow.performance.PerformancePrefs
import io.github.aedev.flow.performance.PerformanceProfile
import io.github.aedev.flow.player.EnhancedMusicPlayerManager
import io.github.aedev.flow.ui.components.musicplayer.common.PreciseProgressWhileStarted
import io.github.aedev.flow.ui.components.musicplayer.full.PlayerAnimatedArtwork
import io.github.aedev.flow.ui.screens.music.AnimatedArtworkViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val UnlockSwipeDistance = 96.dp
private val SkipSwipeDistance = 72.dp

/**
 * Yoink's immersive full-screen lock-screen music player.
 * Mirrors the supplied reference layout while driving real Media3 playback state,
 * dynamic artwork color extraction, Canvas/motion covers, synced lyrics, hardware
 * flashlight torch control, and keyguard-safe Yoink quick-launch.
 */
@Composable
internal fun LockScreenPlayerScreen(
    torchController: LockScreenTorchController,
    onUnlock: () -> Unit,
    onOpenApp: () -> Unit,
    lyricsViewModel: LockScreenLyricsViewModel = hiltViewModel(),
    artworkViewModel: AnimatedArtworkViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val settings by LockScreenPrefs.settings.collectAsState()
    val perfSettings by PerformancePrefs.settings.collectAsState()
    val reducedMotion =
        LockScreenLogic.effectiveReducedMotion(
            userReduced = settings.reducedAnimations,
            batterySaverActive = perfSettings.profile == PerformanceProfile.BATTERY_SAVER,
        )

    val track by EnhancedMusicPlayerManager.currentTrack.collectAsStateWithLifecycle()
    val playerState by EnhancedMusicPlayerManager.playerState.collectAsStateWithLifecycle()
    val position by EnhancedMusicPlayerManager.currentPosition.collectAsStateWithLifecycle()
    val isLiked by EnhancedMusicPlayerManager.isLiked.collectAsStateWithLifecycle()
    val lyrics by lyricsViewModel.lyrics.collectAsStateWithLifecycle()
    val torchOn by torchController.isTorchOn.collectAsState()
    val torchAvailable by torchController.isAvailable.collectAsState()
    val torchError by torchController.errorMessage.collectAsState()

    val song = track ?: return
    PreciseProgressWhileStarted()

    LaunchedEffect(torchError) {
        val msg = torchError ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        torchController.clearError()
    }

    // Dynamic artwork mesh + derived accent tint
    val mesh = rememberBitChordArtworkMesh(if (settings.ambientDisplay) null else song.highResThumbnailUrl)
    val accentColor = remember(mesh, settings.ambientDisplay) {
        if (settings.ambientDisplay) {
            Color.White.copy(alpha = 0.72f)
        } else {
            deriveLockScreenAccent(mesh?.bottomEdgeColor)
        }
    }
    val cardSurface = remember(mesh, settings.ambientDisplay) {
        if (settings.ambientDisplay) {
            Color(0xFF0A0A0D).copy(alpha = 0.85f)
        } else {
            val base = mesh?.bottomEdgeColor ?: Color(0xFF28202C)
            lerp(Color(0xFF141317), base, 0.30f).copy(alpha = 0.62f)
        }
    }
    val circleSurface = remember(mesh) {
        val base = mesh?.bottomEdgeColor ?: Color(0xFF242028)
        lerp(Color(0xFF0E0D11), base, 0.28f).copy(alpha = 0.56f)
    }

    // Optional Canvas / motion cover (honors global animatedArtwork + lock screen toggle)
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val animatedAllowed =
        LockScreenLogic.shouldPlayAnimatedArtwork(
            settingEnabled = settings.animatedArtwork,
            ambientDisplay = settings.ambientDisplay,
            reducedMotion = reducedMotion,
        )
    val artworkEnabledGlobally by artworkViewModel.isEnabled.collectAsState()
    val sources by artworkViewModel.sources.collectAsState()
    val mvOptions by artworkViewModel.musicVideoOptions.collectAsState()
    val loopQuality by artworkViewModel.quality.collectAsState()
    val loadedLoop by artworkViewModel.loop.collectAsState()
    val loopRunning =
        animatedAllowed &&
            artworkEnabledGlobally &&
            lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    LaunchedEffect(song, loopRunning, sources, mvOptions) {
        if (loopRunning) {
            artworkViewModel.load(song, sources, mvOptions)
        } else {
            artworkViewModel.stopLookup()
        }
    }

    val activeLoopVideo =
        if (loopRunning) {
            loadedLoop?.videoFor(song.videoId, tallSpace = settings.tallArtwork)
        } else {
            null
        }
    val isFullScreenCanvas = activeLoopVideo?.isCanvas == true

    // Live clock ticking strictly on system time broadcasts (no polling loop)
    val clockState = rememberSystemClockState()

    // Inline lyrics toggle
    var lyricsExpanded by remember(song.videoId) { mutableStateOf(false) }
    val activeLyrics = lyrics?.takeIf { it.videoId == song.videoId && it.lines.isNotEmpty() }
    LaunchedEffect(settings.showLyrics) {
        if (!settings.showLyrics) lyricsExpanded = false
    }

    // Scrubber drag state
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val durationMs = playerState.duration.coerceAtLeast(0L)
    val displayPositionMs =
        if (isScrubbing && durationMs > 0L) {
            (scrubFraction * durationMs).toLong()
        } else {
            position.coerceIn(0L, if (durationMs > 0L) durationMs else position.coerceAtLeast(0L))
        }
    val sliderFraction =
        if (isScrubbing) {
            scrubFraction
        } else if (durationMs > 0L) {
            (displayPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    // Vertical swipe-up unlocks via Android KeyguardManager
    val unlockPx = with(LocalDensity.current) { UnlockSwipeDistance.toPx() }
    val skipPx = with(LocalDensity.current) { SkipSwipeDistance.toPx() }
    var unlockDragged by remember { mutableFloatStateOf(0f) }
    val saturationMatrix =
        remember(settings.artworkSaturation) {
            ColorMatrix().apply { setToSaturation(settings.artworkSaturation) }
        }
    val transitionMs =
        LockScreenLogic.clampTransitionDurationMs(
            autoTransitions = settings.autoArtworkTransitions,
            reducedMotion = reducedMotion,
        )

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .draggable(
                    state = rememberDraggableState { delta -> unlockDragged += delta },
                    orientation = Orientation.Vertical,
                    onDragStarted = { unlockDragged = 0f },
                    onDragStopped = {
                        if (unlockDragged < -unlockPx) onUnlock()
                    },
                ),
    ) {
        // 1. Dynamic artwork-derived backdrop (or pure OLED black in ambient mode)
        if (!settings.ambientDisplay) {
            LockScreenBackdrop(
                mesh = mesh,
                useBlur = settings.artworkBlur,
                darkness = settings.backgroundDarkness,
                saturation = saturationMatrix,
                transitionMs = transitionMs,
            )
            // Full-screen Spotify Canvas layer when available
            if (isFullScreenCanvas && activeLoopVideo != null) {
                PlayerAnimatedArtwork(
                    video = activeLoopVideo,
                    running = loopRunning,
                    shown = true,
                    quality = loopQuality,
                    dataSourceFactory = artworkViewModel.dataSourceFactory,
                    musicVideoDataSourceFactory = artworkViewModel.musicVideoDataSourceFactory,
                    onFailed = artworkViewModel::onLoopFailed,
                    modifier = Modifier.fillMaxSize(),
                )
                // Soft top & bottom gradient scrim so clock and player card stay crisp
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = (settings.backgroundDarkness * 0.9f).coerceIn(0.1f, 0.72f)),
                                    0.22f to Color.Transparent,
                                    0.60f to Color.Black.copy(alpha = (settings.backgroundDarkness * 0.45f).coerceIn(0.08f, 0.50f)),
                                    1.0f to Color.Black.copy(alpha = (settings.backgroundDarkness + 0.34f).coerceIn(0.45f, 0.92f)),
                                ),
                            ),
                )
            }
        }

        // 2. Foreground layout: Clock → Artwork / Lyrics → Translucent Card → Quick Buttons
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(if (settings.clockStyle == LockScreenClockStyle.COMPACT) 18.dp else 28.dp))

            LockScreenClockHeader(
                time = clockState.time,
                date = clockState.date,
                style = settings.clockStyle,
                font = settings.clockFont,
                dateColor =
                    if (settings.accentDateTint && !settings.ambientDisplay) {
                        accentColor
                    } else {
                        Color.White.copy(alpha = if (settings.ambientDisplay) 0.52f else 0.76f)
                    },
                ambient = settings.ambientDisplay,
            )

            // Middle hero zone: artwork (or full-screen canvas peek) + optional inline lyrics
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 18.dp)
                        .then(
                            if (settings.gestureControls) {
                                Modifier
                                    .pointerInput(song.videoId) {
                                        var dragTotal = 0f
                                        detectHorizontalDragGestures(
                                            onDragStart = { dragTotal = 0f },
                                            onHorizontalDrag = { _, dragAmount -> dragTotal += dragAmount },
                                            onDragEnd = {
                                                when {
                                                    dragTotal < -skipPx -> {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        EnhancedMusicPlayerManager.playNext()
                                                    }
                                                    dragTotal > skipPx -> {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        EnhancedMusicPlayerManager.playPrevious()
                                                    }
                                                }
                                            },
                                        )
                                    }
                                    .pointerInput(Unit) {
                                        detectTapGestures(
                                            onDoubleTap = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                EnhancedMusicPlayerManager.togglePlayPause()
                                            },
                                        )
                                    }
                            } else {
                                Modifier
                            },
                        ),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    lyricsExpanded && activeLyrics != null -> {
                        LockScreenInlineLyrics(
                            lyrics = activeLyrics,
                            positionMs = displayPositionMs,
                            accentColor = accentColor,
                            onSeek = { EnhancedMusicPlayerManager.seekTo(it) },
                            onClose = { lyricsExpanded = false },
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp),
                        )
                    }

                    !settings.ambientDisplay && !isFullScreenCanvas -> {
                        AnimatedContent(
                            targetState = song,
                            transitionSpec = {
                                fadeIn(tween(transitionMs, easing = FastOutSlowInEasing)) togetherWith
                                    fadeOut(tween(transitionMs, easing = FastOutSlowInEasing))
                            },
                            label = "lockScreenCover",
                        ) { displayedTrack ->
                            Box(
                                modifier =
                                    Modifier
                                        .widthIn(max = if (settings.tallArtwork) 310.dp else 300.dp)
                                        .fillMaxWidth(if (settings.tallArtwork) 0.78f else 0.80f)
                                        .aspectRatio(LockScreenLogic.artworkAspectRatio(settings.tallArtwork))
                                        .shadow(
                                            elevation = 24.dp,
                                            shape = RoundedCornerShape(24.dp),
                                            ambientColor = Color.Black.copy(alpha = 0.55f),
                                            spotColor = Color.Black.copy(alpha = 0.65f),
                                        )
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(Color(0xFF141418)),
                            ) {
                                AsyncImage(
                                    model = displayedTrack.highResThumbnailUrl,
                                    contentDescription = displayedTrack.title,
                                    contentScale = ContentScale.Crop,
                                    colorFilter = ColorFilter.colorMatrix(saturationMatrix),
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (activeLoopVideo != null && !activeLoopVideo.isCanvas && displayedTrack.videoId == song.videoId) {
                                    PlayerAnimatedArtwork(
                                        video = activeLoopVideo,
                                        running = loopRunning,
                                        shown = true,
                                        quality = loopQuality,
                                        dataSourceFactory = artworkViewModel.dataSourceFactory,
                                        musicVideoDataSourceFactory = artworkViewModel.musicVideoDataSourceFactory,
                                        onFailed = artworkViewModel::onLoopFailed,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        // Canvas fills background, or ambient mode keeps OLED black calm
                        Spacer(Modifier.fillMaxSize())
                    }
                }
            }

            // Optional single synced lyric preview right above the card when collapsed
            AnimatedVisibility(
                visible = settings.showLyrics && !lyricsExpanded && activeLyrics != null && !settings.ambientDisplay,
                enter = fadeIn(tween(240)),
                exit = fadeOut(tween(180)),
            ) {
                val activeIdx =
                    activeLyrics?.let {
                        LockScreenLogic.activeLyricIndex(it.lines, displayPositionMs, it.offsetMs)
                    } ?: -1
                val previewLine =
                    activeLyrics?.lines?.getOrNull(activeIdx)?.text?.takeIf { it.isNotBlank() }
                if (previewLine != null) {
                    Text(
                        text = previewLine,
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier =
                            Modifier
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                                .clickable { lyricsExpanded = true },
                    )
                }
            }

            // 3. Floating translucent rounded player card (mirrors Screenshot 1)
            LockScreenPlayerCard(
                song = song,
                isPlaying = playerState.isPlaying,
                isLiked = isLiked,
                positionMs = displayPositionMs,
                durationMs = durationMs,
                sliderFraction = sliderFraction,
                accentColor = accentColor,
                cardSurface = cardSurface,
                showSongInfo = settings.showSongInfo,
                showPlaybackControls = settings.showPlaybackControls,
                showLyricsButton = settings.showLyrics,
                lyricsExpanded = lyricsExpanded,
                lyricsAvailable = activeLyrics != null,
                onScrubChange = { frac ->
                    if (!isScrubbing) EnhancedMusicPlayerManager.armSeek()
                    isScrubbing = true
                    scrubFraction = frac
                },
                onScrubFinish = {
                    if (durationMs > 0L) {
                        EnhancedMusicPlayerManager.seekTo((scrubFraction * durationMs).toLong())
                    }
                    isScrubbing = false
                },
                onToggleLike = EnhancedMusicPlayerManager::emitToggleLikeEvent,
                onPrevious = EnhancedMusicPlayerManager::playPrevious,
                onTogglePlayPause = EnhancedMusicPlayerManager::togglePlayPause,
                onNext = EnhancedMusicPlayerManager::playNext,
                onToggleLyrics = {
                    if (activeLyrics != null) {
                        lyricsExpanded = !lyricsExpanded
                    } else {
                        Toast.makeText(context, "No synced lyrics for this track", Toast.LENGTH_SHORT).show()
                    }
                },
            )

            Spacer(Modifier.height(14.dp))

            // 4. Two circular quick-access buttons beneath the player: Flashlight + Yoink
            if (settings.showQuickButtons && !settings.ambientDisplay) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LockScreenCircleButton(
                        surfaceColor =
                            if (torchOn) {
                                Color.White.copy(alpha = 0.90f)
                            } else {
                                circleSurface
                            },
                        borderColor =
                            if (torchOn) {
                                Color.White
                            } else {
                                Color.White.copy(alpha = 0.14f)
                            },
                        contentDescription = if (torchOn) "Turn off flashlight" else "Turn on flashlight",
                        enabled = torchAvailable,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            torchController.toggle()
                        },
                    ) {
                        Icon(
                            imageVector = if (torchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                            contentDescription = null,
                            tint =
                                when {
                                    torchOn -> Color(0xFF141418)
                                    !torchAvailable -> Color.White.copy(alpha = 0.30f)
                                    else -> accentColor.copy(alpha = 0.90f)
                                },
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    LockScreenCircleButton(
                        surfaceColor = circleSurface,
                        borderColor = Color.White.copy(alpha = 0.14f),
                        contentDescription = "Open Yoink Music",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenApp()
                        },
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_yoink_logo_mono),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(accentColor.copy(alpha = 0.94f)),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }

            // Subtle gesture pill at bottom edge (tap also unlocks via keyguard)
            Box(
                modifier =
                    Modifier
                        .padding(top = 6.dp, bottom = 10.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onUnlock)
                        .padding(horizontal = 24.dp, vertical = 6.dp)
                        .semantics { contentDescription = "Swipe up or tap to unlock" },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier
                            .width(108.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (settings.ambientDisplay) 0.25f else 0.72f)),
                )
            }
        }
    }
}

@Composable
private fun LockScreenBackdrop(
    mesh: BitChordArtworkMesh?,
    useBlur: Boolean,
    darkness: Float,
    saturation: ColorMatrix,
    transitionMs: Int,
) {
    var shown by remember { mutableStateOf(mesh) }
    LaunchedEffect(mesh) { shown = mesh }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0A0D))) {
        AnimatedContent(
            targetState = shown,
            transitionSpec = {
                fadeIn(tween(transitionMs, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(transitionMs, easing = FastOutSlowInEasing))
            },
            label = "lockScreenBackdrop",
        ) { targetMesh ->
            if (targetMesh != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val dst = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
                    drawImage(
                        image = if (useBlur) targetMesh.blurred else targetMesh.image,
                        dstOffset = IntOffset.Zero,
                        dstSize = dst,
                        colorFilter = ColorFilter.colorMatrix(saturation),
                        filterQuality = FilterQuality.Low,
                    )
                }
            }
        }
        // Rich top-to-bottom cinematic fade preserving vibrant cover hue behind artwork
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = (darkness * 0.65f).coerceIn(0.05f, 0.70f)),
                            0.38f to Color.Black.copy(alpha = (darkness * 0.20f).coerceIn(0.0f, 0.45f)),
                            0.68f to Color.Black.copy(alpha = (darkness + 0.16f).coerceIn(0.24f, 0.85f)),
                            1.0f to Color.Black.copy(alpha = (darkness + 0.34f).coerceIn(0.45f, 0.94f)),
                        ),
                    ),
        )
    }
}

@Composable
private fun LockScreenClockHeader(
    time: String,
    date: String,
    style: LockScreenClockStyle,
    font: LockScreenClockFont,
    dateColor: Color,
    ambient: Boolean,
) {
    val weight =
        when (font) {
            LockScreenClockFont.BOLD -> FontWeight.Bold
            LockScreenClockFont.MEDIUM -> FontWeight.Medium
            LockScreenClockFont.LIGHT -> FontWeight.Light
        }
    val timeColor = Color.White.copy(alpha = if (ambient) 0.74f else 0.96f)

    if (style == LockScreenClockStyle.COMPACT) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = time,
                color = timeColor,
                fontSize = 21.sp,
                fontWeight = weight,
                letterSpacing = (-0.4).sp,
            )
            Text(
                text = date,
                color = dateColor,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.2).sp,
            )
        }
    } else {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = date,
                color = dateColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.2.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = time,
                color = timeColor,
                fontSize = 64.sp,
                fontWeight = weight,
                letterSpacing = (-2.0).sp,
                lineHeight = 68.sp,
            )
        }
    }
}

@Composable
private fun LockScreenPlayerCard(
    song: MusicTrack,
    isPlaying: Boolean,
    isLiked: Boolean,
    positionMs: Long,
    durationMs: Long,
    sliderFraction: Float,
    accentColor: Color,
    cardSurface: Color,
    showSongInfo: Boolean,
    showPlaybackControls: Boolean,
    showLyricsButton: Boolean,
    lyricsExpanded: Boolean,
    lyricsAvailable: Boolean,
    onScrubChange: (Float) -> Unit,
    onScrubFinish: () -> Unit,
    onToggleLike: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleLyrics: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(cardSurface)
                .border(0.75.dp, Color.White.copy(alpha = 0.11f), shape)
                .padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showSongInfo) {
            Text(
                text = song.title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = song.artist,
                color = Color.White.copy(alpha = 0.68f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
        }

        // Scrubber flanked by elapsed & remaining timestamps
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = formatBitChordTime(positionMs),
                color = accentColor.copy(alpha = 0.88f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
            BitChordThinSlider(
                value = sliderFraction,
                onValueChange = onScrubChange,
                onValueChangeFinished = onScrubFinish,
                idleHeight = 4.5.dp,
                activeHeight = 7.dp,
                activeColor = accentColor.copy(alpha = 0.90f),
                inactiveColor = accentColor.copy(alpha = 0.24f),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatBitChordRemaining(positionMs, durationMs),
                color = accentColor.copy(alpha = 0.88f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        if (showPlaybackControls) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onToggleLike) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (isLiked) "Remove favorite" else "Favorite",
                        tint = if (isLiked) accentColor else accentColor.copy(alpha = 0.86f),
                        modifier = Modifier.size(25.dp),
                    )
                }
                IconButton(onClick = onPrevious) {
                    Icon(
                        imageVector = Icons.Rounded.FastRewind,
                        contentDescription = "Previous track",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(40.dp),
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = "Next track",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }
                if (showLyricsButton) {
                    IconButton(onClick = onToggleLyrics) {
                        Icon(
                            imageVector = BitChordIcons.LyricsQuote,
                            contentDescription = if (lyricsExpanded) "Hide lyrics" else "Show lyrics",
                            tint =
                                when {
                                    lyricsExpanded -> Color.White
                                    lyricsAvailable -> accentColor.copy(alpha = 0.90f)
                                    else -> Color.White.copy(alpha = 0.34f)
                                },
                            modifier = Modifier.size(23.dp),
                        )
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }
        }
    }
}

@Composable
private fun LockScreenCircleButton(
    surfaceColor: Color,
    borderColor: Color,
    contentDescription: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(surfaceColor)
                .border(0.75.dp, borderColor, CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun LockScreenInlineLyrics(
    lyrics: LockScreenLyrics,
    positionMs: Long,
    accentColor: Color,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeIdx = LockScreenLogic.activeLyricIndex(lyrics.lines, positionMs, lyrics.offsetMs)
    val listState = rememberLazyListState()

    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0) {
            listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    LazyColumn(
        state = listState,
        modifier =
            modifier
                .clip(RoundedCornerShape(22.dp))
                .background(Color.Black.copy(alpha = 0.30f))
                .clickable(onClick = onClose)
                .heightIn(min = 120.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(
            items = lyrics.lines,
            key = { index, line -> "${line.time}_$index" },
        ) { index, line ->
            val isActive = index == activeIdx
            val isPast = index < activeIdx
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onSeek((line.time + lyrics.offsetMs).coerceAtLeast(0L)) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = line.text,
                    color =
                        when {
                            isActive -> Color.White
                            isPast -> Color.White.copy(alpha = 0.42f)
                            else -> Color.White.copy(alpha = 0.56f)
                        },
                    fontSize = if (isActive) 22.sp else 18.sp,
                    lineHeight = if (isActive) 28.sp else 24.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                if (!line.translation.isNullOrBlank()) {
                    Text(
                        text = line.translation,
                        color = accentColor.copy(alpha = if (isActive) 0.88f else 0.44f),
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

private data class ClockSnapshot(
    val time: String,
    val date: String,
)

@Composable
private fun rememberSystemClockState(): ClockSnapshot {
    val context = LocalContext.current
    fun readNow(): ClockSnapshot {
        val cal = Calendar.getInstance()
        val is24 = DateFormat.is24HourFormat(context)
        val time = LockScreenLogic.formatClockTime(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), is24)
        val dateFormat = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        return ClockSnapshot(time = time, date = dateFormat.format(Date(cal.timeInMillis)))
    }

    var snapshot by remember { mutableStateOf(readNow()) }

    DisposableEffect(context) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    snapshot = readNow()
                }
            }
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    return snapshot
}

private fun deriveLockScreenAccent(seed: Color?): Color {
    if (seed == null) return Color(0xFFD6A8FF)
    val lifted = lerp(seed, Color.White, 0.34f)
    return if (lifted.luminance() < 0.32f) lerp(lifted, Color.White, 0.32f) else lifted
}
