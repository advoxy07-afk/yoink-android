/*
 * Authentic BitChord Synchronized Lyrics panel:
 * compact artwork header, large bold word-by-word swept lyrics with smooth
 * continuous fill interpolation, non-fighting centered auto-scroll, seek snap,
 * track-change reset, floating "Sync" return pill, tap-to-seek, fine/coarse
 * offset stepper, share action, translate/romanize pills, and provider link.
 *
 * Performance architecture: accepts `positionProvider: () -> Long` instead of a
 * raw `Long` so high-frequency 60fps playhead ticks ONLY invalidate the active
 * lyric row and a `derivedStateOf` index tracker — eliminating whole-list
 * recomposition and scroll jitter.
 *
 * Adapted from BitChord (https://github.com/TeamBitChord/BitChord) — GPL-3.0 License.
 */
package com.music.bitchord.ui.player

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.ui.graphics.FADE_CURVE_STOPS
import com.music.bitchord.ui.graphics.smootherStep
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.settings.BitChordMusicSettings
import io.github.aedev.flow.data.lyrics.LyricsEntry
import io.github.aedev.flow.data.music.model.MusicTrack
import io.github.aedev.flow.ui.components.musicplayer.rechord.findActiveLyricIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
internal fun BitChordLyricsPanel(
    track: MusicTrack,
    artUrl: String,
    lines: List<LyricsEntry>,
    plainLyrics: String?,
    providerName: String,
    positionProvider: () -> Long,
    syncOffsetMs: Long,
    isPlaying: Boolean,
    isLoading: Boolean,
    isLiked: Boolean,
    showTranslation: Boolean,
    showRomanization: Boolean,
    hasTranslation: Boolean,
    hasRomanization: Boolean,
    statusBarTop: Dp,
    musicSettings: BitChordMusicSettings = BitChordMusicSettings(),
    onCollapse: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenMore: () -> Unit,
    onSeekToLine: (Long) -> Unit,
    onToggleTranslation: () -> Unit,
    onToggleRomanization: () -> Unit,
    onOpenSources: () -> Unit,
    onAdjustOffsetMs: (Long) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // Keep screen awake while reading lyrics if opted in
    DisposableEffect(view, musicSettings.keepScreenOnLyrics) {
        val prev = view.keepScreenOn
        if (musicSettings.keepScreenOnLyrics) {
            view.keepScreenOn = true
        }
        onDispose {
            view.keepScreenOn = prev
        }
    }

    val currentPosProvider by rememberUpdatedState(positionProvider)
    val currentSyncOffset by rememberUpdatedState(syncOffsetMs)
    val effectivePosProvider = remember { { currentPosProvider() + currentSyncOffset } }

    // Only invalidates when the ACTIVE LINE INDEX actually changes (not 60 times/sec!)
    val activeIndex by remember(lines) {
        derivedStateOf {
            if (lines.isEmpty()) -1 else findActiveLyricIndex(lines, effectivePosProvider(), 0L)
        }
    }

    var userBrowsing by remember(track.videoId) { mutableStateOf(false) }
    var showOffsetControls by remember { mutableStateOf(false) }
    var showManualEditor by remember { mutableStateOf(false) }
    var manualDraft by remember { mutableStateOf("") }
    var hasManualLyrics by remember(track.videoId) { mutableStateOf(false) }
    var lastScrolledIndex by remember(track.videoId) { mutableIntStateOf(-1) }
    var lastEffectivePosMs by remember(track.videoId) { mutableLongStateOf(effectivePosProvider()) }

    val importLrcLauncher =
        androidx.activity.compose.rememberLauncherForActivityResult(
            contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val parsed =
                    runCatching {
                        val raw =
                            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                                .orEmpty()
                        BitChordLyricsIO.parseLrcInput(raw)
                    }.getOrNull().orEmpty()
                if (parsed.isEmpty()) {
                    android.widget.Toast.makeText(
                        context,
                        "No valid LRC timestamps found in file",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    io.github.aedev.flow.data.lyrics.LyricsCacheManager.saveManualLyrics(
                        context = context,
                        videoId = track.videoId,
                        entries = parsed,
                        source = "Imported LRC",
                    )
                    hasManualLyrics = true
                    android.widget.Toast.makeText(
                        context,
                        "Imported ${parsed.size} lines offline",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }

    val exportLrcLauncher =
        androidx.activity.compose.rememberLauncherForActivityResult(
            contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain"),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val content =
                    BitChordLyricsIO.formatLrcExport(
                        syncedLines = lines,
                        plainLyrics = plainLyrics,
                        title = track.title,
                        artist = track.artist,
                    )
                val ok =
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
                        true
                    }.getOrDefault(false)
                android.widget.Toast.makeText(
                    context,
                    if (ok) "Exported .lrc lyrics" else "Failed to write .lrc file",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }

    // Reset scroll & state cleanly whenever the track changes
    LaunchedEffect(track.videoId) {
        userBrowsing = false
        lastScrolledIndex = -1
        lastEffectivePosMs = effectivePosProvider()
        hasManualLyrics = io.github.aedev.flow.data.lyrics.LyricsCacheManager.isManual(context, track.videoId)
        runCatching { listState.scrollToItem(0, 0) }
    }

    // Detect manual scrolling with a non-fighting grace window
    LaunchedEffect(listState.isScrollInProgress, musicSettings.lyricsAutoScroll) {
        if (listState.isScrollInProgress) {
            userBrowsing = true
        } else if (userBrowsing && musicSettings.lyricsAutoScroll) {
            delay(BitChordLyricsSync.MANUAL_SCROLL_GRACE_MS)
            userBrowsing = false
        }
    }

    // Smooth auto-scroll on line change; immediate snap on intentional seek jump
    LaunchedEffect(activeIndex, userBrowsing, lines.size, musicSettings.lyricsAutoScroll) {
        val nowPos = effectivePosProvider()
        val jumped = BitChordLyricsSync.isSeekJump(lastEffectivePosMs, nowPos)
        lastEffectivePosMs = nowPos

        if (
            BitChordLyricsSync.shouldScrollToActive(
                activeIndex = activeIndex,
                lastScrolledIndex = lastScrolledIndex,
                lineCount = lines.size,
                userBrowsing = userBrowsing,
                autoScrollEnabled = musicSettings.lyricsAutoScroll,
            )
        ) {
            val target = BitChordLyricsSync.scrollTargetIndex(activeIndex)
            lastScrolledIndex = activeIndex
            runCatching {
                if (jumped) {
                    listState.scrollToItem(index = target, scrollOffset = 0)
                } else {
                    listState.animateScrollToItem(index = target, scrollOffset = 0)
                }
            }
        }
    }

    val blurAllowed = musicSettings.lyricsBlurInactive && !musicSettings.reduceDynamicBlur
    val fontScale = musicSettings.lyricsFontScale
    val baseFontSp = (27f * fontScale).sp
    val baseLineHeightSp = (33f * fontScale).sp
    val plainFontSp = (24f * fontScale).sp
    val plainLineHeightSp = (31f * fontScale).sp
    val canShare = lines.isNotEmpty() || !plainLyrics.isNullOrBlank()

    Column(
        modifier = Modifier.fillMaxSize().padding(top = statusBarTop),
    ) {
        // Drag handle pill
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCollapse)
                    .padding(top = 10.dp, bottom = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.42f)),
            )
        }

        // Compact header row
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = artUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .bitChordThumbnailBorder(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.1f))
                        .clickable(onClick = onCollapse),
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .clickable(onClick = onCollapse),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (track.isExplicit == true) {
                        BitChordExplicitBadge(tint = Color.White.copy(alpha = 0.72f))
                    }
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = track.artist,
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier =
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleLike),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isLiked) BitChordIcons.StarFilled else BitChordIcons.Star,
                    contentDescription = "Favorite",
                    tint = if (isLiked) BitChordTokens.YoinkLavender else Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(21.dp),
                )
            }
            Box(
                modifier =
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenMore),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = "More",
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(23.dp),
                )
            }
        }

        // Scrollable Synchronized Lyrics Field with top/bottom smootherstep feather fade
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush =
                                    Brush.verticalGradient(
                                        colorStops =
                                            Array(FADE_CURVE_STOPS + 1) { i ->
                                                val t = i / FADE_CURVE_STOPS.toFloat()
                                                t to Color.Black.copy(alpha = smootherStep(t))
                                            },
                                        startY = 0f,
                                        endY = size.height * 0.11f,
                                    ),
                                blendMode = BlendMode.DstIn,
                            )
                            drawRect(
                                brush =
                                    Brush.verticalGradient(
                                        colorStops =
                                            Array(FADE_CURVE_STOPS + 1) { i ->
                                                val t = i / FADE_CURVE_STOPS.toFloat()
                                                t to Color.Black.copy(alpha = 1f - smootherStep(t))
                                            },
                                        startY = size.height * 0.85f,
                                        endY = size.height,
                                    ),
                                blendMode = BlendMode.DstIn,
                            )
                        },
            ) {
                when {
                    lines.isNotEmpty() -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 30.dp, bottom = 108.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            itemsIndexed(
                                items = lines,
                                key = { idx, entry -> "${idx}_${entry.time}" },
                                contentType = { _, _ -> "lyric_line" },
                            ) { idx, entry ->
                                val distance = if (activeIndex >= 0) abs(idx - activeIndex) else idx
                                val isActiveLine = idx == activeIndex
                                BitChordLyricRow(
                                    entry = entry,
                                    isActive = isActiveLine,
                                    distanceFromActive = distance,
                                    isPast = activeIndex >= 0 && idx < activeIndex,
                                    positionProvider = effectivePosProvider,
                                    wordByWord = musicSettings.lyricsWordByWord,
                                    smoothSweep = musicSettings.lyricsSmoothSweep,
                                    fontSizeSp = baseFontSp.value,
                                    lineHeightSp = baseLineHeightSp.value,
                                    showTranslation = showTranslation,
                                    showRomanization = showRomanization,
                                    blurInactive = blurAllowed && !userBrowsing && isPlaying,
                                    onClick = {
                                        lastEffectivePosMs = entry.time
                                        userBrowsing = false
                                        onSeekToLine(entry.time)
                                    },
                                )
                            }
                        }
                    }
                    !plainLyrics.isNullOrBlank() -> {
                        val plainLines = remember(plainLyrics) { BitChordLyricsSync.splitPlainLyrics(plainLyrics) }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            itemsIndexed(plainLines, key = { idx, _ -> "plain_$idx" }) { _, line ->
                                Text(
                                    text = line,
                                    color = Color.White.copy(alpha = 0.86f),
                                    fontSize = plainFontSp,
                                    lineHeight = plainLineHeightSp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.4).sp,
                                )
                            }
                        }
                    }
                    isLoading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White.copy(alpha = 0.85f),
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(28.dp),
                                )
                                Text(
                                    "Finding synchronized lyrics…",
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                    else -> {
                        Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = BitChordIcons.LyricsQuote,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.35f),
                                    modifier = Modifier.size(38.dp),
                                )
                                Text(
                                    text = "Lyrics not available for this track",
                                    color = Color.White.copy(alpha = 0.76f),
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Box(
                                    modifier =
                                        Modifier
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.16f))
                                            .clickable(onClick = onOpenSources)
                                            .padding(horizontal = 18.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        "Search lyrics sources",
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating "Sync" return pill when the user scrolls away from the active line
            androidx.compose.animation.AnimatedVisibility(
                visible = userBrowsing && lines.isNotEmpty() && activeIndex >= 0,
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { it / 2 },
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp),
            ) {
                Row(
                    modifier =
                        Modifier
                            .clip(CircleShape)
                            .background(Color(0xD91A1A22))
                            .border(0.75.dp, BitChordTokens.YoinkLavender.copy(alpha = 0.48f), CircleShape)
                            .clickable {
                                userBrowsing = false
                                val target = BitChordLyricsSync.scrollTargetIndex(activeIndex)
                                lastScrolledIndex = activeIndex
                                scope.launch {
                                    runCatching { listState.animateScrollToItem(target, 0) }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        tint = BitChordTokens.YoinkLavender,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Sync",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Inline sync offset adjustment stepper & Lyrics Studio tools
        AnimatedVisibility(visible = showOffsetControls) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.5.dp, Color.White.copy(alpha = 0.10f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OffsetChip("-0.5s") { onAdjustOffsetMs(-BitChordLyricsSync.OFFSET_STEP_COARSE_MS) }
                        OffsetChip("-0.1s") { onAdjustOffsetMs(-BitChordLyricsSync.OFFSET_STEP_FINE_MS) }
                    }
                    Text(
                        text = BitChordLyricsSync.formatOffsetLabel(syncOffsetMs),
                        color = if (syncOffsetMs == 0L) Color.White.copy(alpha = 0.80f) else BitChordTokens.YoinkLavender,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .clickable(enabled = syncOffsetMs != 0L) { onAdjustOffsetMs(-syncOffsetMs) }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OffsetChip("+0.1s") { onAdjustOffsetMs(BitChordLyricsSync.OFFSET_STEP_FINE_MS) }
                        OffsetChip("+0.5s") { onAdjustOffsetMs(BitChordLyricsSync.OFFSET_STEP_COARSE_MS) }
                    }
                }
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.11f))
                            .border(0.5.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OffsetChip("Import .lrc") {
                        importLrcLauncher.launch(arrayOf("text/*", "application/octet-stream"))
                    }
                    if (canShare) {
                        OffsetChip("Export .lrc") {
                            exportLrcLauncher.launch(BitChordLyricsIO.buildExportFilename(track.title, track.artist))
                        }
                    }
                    OffsetChip("Edit") {
                        manualDraft =
                            BitChordLyricsIO.formatLrcExport(
                                syncedLines = lines,
                                plainLyrics = plainLyrics,
                                title = track.title,
                                artist = track.artist,
                            )
                        showManualEditor = true
                    }
                    if (hasManualLyrics) {
                        OffsetChip("Revert") {
                            scope.launch {
                                io.github.aedev.flow.data.lyrics.LyricsCacheManager.clearManual(context, track.videoId)
                                hasManualLyrics = false
                                android.widget.Toast.makeText(
                                    context,
                                    "Manual override cleared",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                }
            }
        }

        if (showManualEditor) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showManualEditor = false },
                title = { Text("Edit Lyrics (LRC)") },
                text = {
                    androidx.compose.material3.OutlinedTextField(
                        value = manualDraft,
                        onValueChange = { manualDraft = it },
                        placeholder = { Text("[00:10.00] First line…") },
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            val parsed = BitChordLyricsIO.parseLrcInput(manualDraft)
                            showManualEditor = false
                            if (parsed.isNotEmpty()) {
                                scope.launch {
                                    io.github.aedev.flow.data.lyrics.LyricsCacheManager.saveManualLyrics(
                                        context = context,
                                        videoId = track.videoId,
                                        entries = parsed,
                                        source = "Manual Edit",
                                    )
                                    hasManualLyrics = true
                                    android.widget.Toast.makeText(
                                        context,
                                        "Saved ${parsed.size} synced lines offline",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            } else {
                                android.widget.Toast.makeText(
                                    context,
                                    "Add [mm:ss.xx] timestamps to save synced lyrics",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    ) { Text("Save") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { showManualEditor = false }) { Text("Cancel") }
                },
            )
        }

        // Floating circular action pills: Translate | Romanize | Share | Sync Offset
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                BitChordLyricsPill(
                    active = showTranslation && hasTranslation,
                    enabled = hasTranslation || lines.isNotEmpty(),
                    onClick = onToggleTranslation,
                ) { tint ->
                    Icon(Icons.Rounded.Language, contentDescription = "Translate lyrics", tint = tint, modifier = Modifier.size(19.dp))
                }
                BitChordLyricsPill(
                    active = showRomanization && hasRomanization,
                    enabled = hasRomanization || lines.isNotEmpty(),
                    onClick = onToggleRomanization,
                ) { tint ->
                    Icon(Icons.Rounded.Translate, contentDescription = "Romanize lyrics", tint = tint, modifier = Modifier.size(19.dp))
                }
                BitChordLyricsPill(
                    active = false,
                    enabled = canShare,
                    onClick = {
                        val payload =
                            BitChordLyricsSync.formatShareLyricsText(
                                title = track.title,
                                artist = track.artist,
                                lines = lines,
                                plainLyrics = plainLyrics,
                            )
                        val shareIntent =
                            Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "${track.title} — ${track.artist}")
                                putExtra(Intent.EXTRA_TEXT, payload)
                            }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "Share lyrics"))
                        }
                    },
                ) { tint ->
                    Icon(Icons.Rounded.Share, contentDescription = "Share lyrics", tint = tint, modifier = Modifier.size(17.dp))
                }
            }
            BitChordLyricsPill(
                active = showOffsetControls || syncOffsetMs != 0L,
                enabled = true,
                onClick = { showOffsetControls = !showOffsetControls },
            ) { tint ->
                Icon(Icons.Rounded.Tune, contentDescription = "Lyrics sync offset", tint = tint, modifier = Modifier.size(18.dp))
            }
        }

        // Underlined lyrics provider attribution link
        val displayProvider = providerName.takeIf { it.isNotBlank() } ?: if (lines.isNotEmpty()) "Synced" else "Search providers"
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 2.dp),
        ) {
            Text(
                text = if (lines.isNotEmpty() || !plainLyrics.isNullOrBlank()) "Lyrics by $displayProvider" else displayProvider,
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable(onClick = onOpenSources).padding(vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun OffsetChip(
    label: String,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier =
            Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .clickable(onClick = onClick)
                .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

@Composable
private fun BitChordLyricsPill(
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable (Color) -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (active) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.16f),
        animationSpec = tween(200),
        label = "lyricPillBg",
    )
    val tint = if (active) Color(0xFF1A1A20) else Color.White.copy(alpha = if (enabled) 0.90f else 0.42f)
    Box(
        modifier =
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(bg)
                .border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content(tint)
    }
}

@Composable
private fun BitChordLyricRow(
    entry: LyricsEntry,
    isActive: Boolean,
    distanceFromActive: Int,
    isPast: Boolean,
    positionProvider: () -> Long,
    wordByWord: Boolean,
    smoothSweep: Boolean,
    fontSizeSp: Float,
    lineHeightSp: Float,
    showTranslation: Boolean,
    showRomanization: Boolean,
    blurInactive: Boolean,
    onClick: () -> Unit,
) {
    val targetAlpha =
        when {
            isActive -> 1f
            distanceFromActive == 1 -> if (isPast) 0.34f else 0.56f
            distanceFromActive == 2 -> if (isPast) 0.22f else 0.42f
            else -> if (isPast) 0.14f else 0.28f
        }
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "lyricAlpha",
    )
    val targetBlur =
        if (!blurInactive || isActive) {
            0f
        } else {
            when (distanceFromActive) {
                1 -> 0.7f
                2 -> 1.5f
                else -> 2.4f
            }
        }
    val animatedBlur by animateFloatAsState(
        targetValue = targetBlur,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "lyricBlur",
    )
    val scale by animateFloatAsState(
        targetValue = if (isActive) 1.0f else 0.965f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "lyricScale",
    )

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .then(
                    if (animatedBlur > 0.05f) {
                        Modifier.blur(animatedBlur.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                    } else {
                        Modifier
                    },
                )
                .padding(vertical = 2.dp),
    ) {
        val words = entry.words
        if (isActive && wordByWord && !words.isNullOrEmpty()) {
            // ONLY the active lyric row reads the 60fps positionProvider — zero list-wide churn!
            val activeAnnotated by remember(entry, smoothSweep) {
                derivedStateOf {
                    val posMs = positionProvider()
                    val dimColor = Color.White.copy(alpha = 0.40f)
                    val litColor = Color.White
                    buildAnnotatedString {
                        words.forEachIndexed { idx, w ->
                            val frac =
                                if (smoothSweep) {
                                    BitChordLyricsSync.wordFillFraction(posMs, w.startTime, w.endTime)
                                } else {
                                    if (posMs >= w.startTime) 1f else 0f
                                }
                            val wordColor = lerp(dimColor, litColor, smootherStep(frac))
                            withStyle(
                                SpanStyle(
                                    color = wordColor,
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                            ) {
                                append(w.text)
                            }
                            if (idx < words.lastIndex && !w.text.endsWith(" ")) append(" ")
                        }
                    }
                }
            }
            Text(
                text = activeAnnotated,
                style =
                    TextStyle(
                        fontSize = fontSizeSp.sp,
                        lineHeight = lineHeightSp.sp,
                        letterSpacing = (-0.5).sp,
                    ),
            )
        } else {
            Text(
                text = entry.text.ifBlank { "•••" },
                color = Color.White.copy(alpha = if (isActive) 1f else alpha),
                style =
                    TextStyle(
                        fontSize = fontSizeSp.sp,
                        lineHeight = lineHeightSp.sp,
                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                    ),
            )
        }
        val romanizationText = entry.romanization
        if (showRomanization && !romanizationText.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = romanizationText,
                color = Color.White.copy(alpha = (alpha * 0.72f).coerceIn(0.18f, 0.78f)),
                fontSize = (15f * (fontSizeSp / 27f).coerceIn(0.88f, 1.25f)).sp,
                fontWeight = FontWeight.Medium,
            )
        }
        val translationText = entry.translation
        if (showTranslation && !translationText.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = translationText,
                color = BitChordTokens.YoinkLavender.copy(alpha = (alpha * 0.86f).coerceIn(0.22f, 0.88f)),
                fontSize = (15f * (fontSizeSp / 27f).coerceIn(0.88f, 1.25f)).sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
