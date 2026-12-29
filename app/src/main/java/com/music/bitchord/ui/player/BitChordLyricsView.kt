/*
 * Authentic BitChord Synchronized Lyrics panel matching Screenshot 3:
 * compact artwork header, large bold word-by-word swept lyrics with progressive
 * distance blur/fade, smooth centered auto-scroll, tap-to-seek, circular
 * translate / romanize / sync pills, and underlined provider attribution.
 *
 * Adapted from BitChord (https://github.com/TeamBitChord/BitChord) — GPL-3.0 License.
 */
package com.music.bitchord.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.layout.ContentScale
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
import io.github.aedev.flow.data.lyrics.LyricsEntry
import io.github.aedev.flow.data.music.model.MusicTrack
import io.github.aedev.flow.ui.components.musicplayer.rechord.findActiveLyricIndex
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
internal fun BitChordLyricsPanel(
    track: MusicTrack,
    artUrl: String,
    lines: List<LyricsEntry>,
    plainLyrics: String?,
    providerName: String,
    positionMs: Long,
    syncOffsetMs: Long,
    isPlaying: Boolean,
    isLoading: Boolean,
    isLiked: Boolean,
    showTranslation: Boolean,
    showRomanization: Boolean,
    hasTranslation: Boolean,
    hasRomanization: Boolean,
    statusBarTop: Dp,
    onCollapse: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenMore: () -> Unit,
    onSeekToLine: (Long) -> Unit,
    onToggleTranslation: () -> Unit,
    onToggleRomanization: () -> Unit,
    onOpenSources: () -> Unit,
    onAdjustOffsetMs: (Long) -> Unit,
) {
    val listState = rememberLazyListState()
    val effectivePosMs = positionMs + syncOffsetMs
    val activeIndex = remember(lines, effectivePosMs) { findActiveLyricIndex(lines, effectivePosMs, 0L) }

    var userBrowsing by remember { mutableStateOf(false) }
    var showOffsetControls by remember { mutableStateOf(false) }

    // Detect manual scrolling so auto-scroll doesn't fight the user
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            userBrowsing = true
        } else if (userBrowsing) {
            delay(3200L)
            userBrowsing = false
        }
    }

    // Keep the currently sung lyric line comfortably positioned near upper-middle (Screenshot 3!)
    LaunchedEffect(activeIndex, userBrowsing, lines.size) {
        if (!userBrowsing && lines.isNotEmpty() && activeIndex >= 0) {
            val target = (activeIndex - 1).coerceAtLeast(0)
            runCatching {
                listState.animateScrollToItem(index = target, scrollOffset = 0)
            }
        }
    }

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

        // Compact header row (matches Screenshot 3: small rounded square art + [E] Title + Artist + Star + More)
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
                    .fillMaxWidth()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        // Top fade
                        drawRect(
                            brush =
                                Brush.verticalGradient(
                                    colorStops =
                                        Array(FADE_CURVE_STOPS + 1) { i ->
                                            val t = i / FADE_CURVE_STOPS.toFloat()
                                            t to Color.Black.copy(alpha = smootherStep(t))
                                        },
                                    startY = 0f,
                                    endY = size.height * 0.12f,
                                ),
                            blendMode = BlendMode.DstIn,
                        )
                        // Bottom fade
                        drawRect(
                            brush =
                                Brush.verticalGradient(
                                    colorStops =
                                        Array(FADE_CURVE_STOPS + 1) { i ->
                                            val t = i / FADE_CURVE_STOPS.toFloat()
                                            t to Color.Black.copy(alpha = 1f - smootherStep(t))
                                        },
                                    startY = size.height * 0.84f,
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
                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 100.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        itemsIndexed(lines, key = { idx, entry -> "${idx}_${entry.time}" }) { idx, entry ->
                            val distance = if (activeIndex >= 0) abs(idx - activeIndex) else idx
                            val isActiveLine = idx == activeIndex
                            BitChordLyricRow(
                                entry = entry,
                                isActive = isActiveLine,
                                distanceFromActive = distance,
                                isPast = activeIndex >= 0 && idx < activeIndex,
                                positionMs = effectivePosMs,
                                showTranslation = showTranslation,
                                showRomanization = showRomanization,
                                blurInactive = !userBrowsing && isPlaying,
                                onClick = { onSeekToLine(entry.time) },
                            )
                        }
                    }
                }
                !plainLyrics.isNullOrBlank() -> {
                    val plainLines = remember(plainLyrics) { plainLyrics.lines().filter { it.isNotBlank() } }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        itemsIndexed(plainLines) { _, line ->
                            Text(
                                text = line,
                                color = Color.White.copy(alpha = 0.84f),
                                fontSize = 25.sp,
                                lineHeight = 31.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                            )
                        }
                    }
                }
                isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(color = Color.White.copy(alpha = 0.85f), strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                            Text("Finding synchronized lyrics…", color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp)
                        }
                    }
                }
                else -> {
                    Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                Text("Search lyrics sources", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }

        // Inline sync offset adjustment bar (when tuned)
        if (showOffsetControls) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Sync offset", color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "-0.2s",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onAdjustOffsetMs(-200L) }.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    Text(
                        "${if (syncOffsetMs >= 0) "+" else ""}${syncOffsetMs / 1000.0}s",
                        color = BitChordTokens.YoinkLavender,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "+0.2s",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onAdjustOffsetMs(200L) }.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }

        // Floating circular action pills matching Screenshot 3: Globe (Translate), 文A (Romanize), Right pill (Sync/Sources)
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
            }
            BitChordLyricsPill(
                active = showOffsetControls || syncOffsetMs != 0L,
                enabled = true,
                onClick = { showOffsetControls = !showOffsetControls },
            ) { tint ->
                Icon(Icons.Rounded.Tune, contentDescription = "Lyrics sync offset", tint = tint, modifier = Modifier.size(18.dp))
            }
        }

        // Underlined lyrics provider attribution link (exact Screenshot 3: "Lyrics by LRCLIB" / provider)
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
    positionMs: Long,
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
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "lyricAlpha",
    )
    val blurDp =
        if (!blurInactive || isActive) {
            0.dp
        } else {
            when (distanceFromActive) {
                1 -> 0.8.dp
                2 -> 1.8.dp
                else -> 3.0.dp
            }
        }
    val scale by animateFloatAsState(
        targetValue = if (isActive) 1.0f else 0.97f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "lyricScale",
    )

    val textContent =
        remember(entry, isActive, positionMs, alpha) {
            val words = entry.words
            if (isActive && !words.isNullOrEmpty()) {
                buildAnnotatedString {
                    words.forEachIndexed { idx, w ->
                        val sung = positionMs >= w.startTime
                        withStyle(
                            SpanStyle(
                                color = if (sung) Color.White else Color.White.copy(alpha = 0.48f),
                                fontWeight = FontWeight.ExtraBold,
                            ),
                        ) {
                            append(w.text)
                        }
                        if (idx < words.lastIndex && !w.text.endsWith(" ")) append(" ")
                    }
                }
            } else {
                buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = Color.White.copy(alpha = alpha),
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                        ),
                    ) {
                        append(entry.text.ifBlank { "•••" })
                    }
                }
            }
        }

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
                    if (blurDp > 0.dp) Modifier.blur(blurDp, edgeTreatment = BlurredEdgeTreatment.Unbounded) else Modifier,
                )
                .padding(vertical = 2.dp),
    ) {
        Text(
            text = textContent,
            style =
                TextStyle(
                    fontSize = 27.sp,
                    lineHeight = 33.sp,
                    letterSpacing = (-0.5).sp,
                ),
        )
        val romanizationText = entry.romanization
        if (showRomanization && !romanizationText.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = romanizationText,
                color = Color.White.copy(alpha = (alpha * 0.72f).coerceIn(0.18f, 0.78f)),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        val translationText = entry.translation
        if (showTranslation && !translationText.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = translationText,
                color = BitChordTokens.YoinkLavender.copy(alpha = (alpha * 0.85f).coerceIn(0.22f, 0.88f)),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
