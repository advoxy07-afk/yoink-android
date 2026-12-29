/*
 * ReChord Poster stage: full-bleed artwork with sweeping upward arc mask, interactive
 * curved rim scrubber, and expressive concert-poster synced lyrics typography.
 * Inspired by dabestakoh/ReChord (GPL-3.0) & Mochy Music by @realidkroo (GPL-3.0).
 */
package io.github.aedev.flow.ui.components.musicplayer.rechord

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

class ReChordPosterArcShape(
    private val leftYFraction: Float = 0.95f,
    private val rightYFraction: Float = 0.70f,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path =
            Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height * rightYFraction)
                quadraticTo(
                    size.width * 0.52f,
                    size.height * (leftYFraction - 0.01f),
                    0f,
                    size.height * leftYFraction,
                )
                close()
            }
        return Outline.Generic(path)
    }
}

@Composable
fun ReChordPosterArtworkArc(
    artworkUrl: String?,
    progress: Float,
    accentColor: Color,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    arcHeight: ReChordPosterArcHeight = ReChordPosterArcHeight.BALANCED,
) {
    val leftY = arcHeight.leftYFraction
    val rightY = arcHeight.rightYFraction

    Box(modifier = modifier.fillMaxWidth()) {
        AsyncImage(
            model = artworkUrl,
            contentDescription = "Poster artwork",
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        shape = ReChordPosterArcShape(leftY, rightY)
                        clip = true
                    },
        )
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            onSeekFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                        }
                    }.pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            onSeekFraction((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                        }
                    },
        ) {
            val fullPath =
                Path().apply {
                    moveTo(0f, size.height * leftY)
                    quadraticTo(
                        size.width * 0.52f,
                        size.height * (leftY - 0.01f),
                        size.width,
                        size.height * rightY,
                    )
                }
            drawPath(
                path = fullPath,
                color = Color.White.copy(alpha = 0.24f),
                style = Stroke(width = 8.5f, cap = StrokeCap.Round),
            )
            val measure = PathMeasure()
            measure.setPath(fullPath, false)
            val seg = Path()
            val stopDist = measure.length * progress.coerceIn(0f, 1f)
            if (stopDist > 1f) {
                measure.getSegment(0f, stopDist, seg, startWithMoveTo = true)
                drawPath(
                    path = seg,
                    color = accentColor,
                    style = Stroke(width = 10f, cap = StrokeCap.Round),
                )
                drawCircle(color = Color.White, radius = 8.5f, center = measure.getPosition(stopDist))
            }
        }
    }
}

/**
 * Computes concert-poster word scale factors (adapted from ReChord's PosterExpressiveLyrics):
 * emphasizes the shortest word >= 3 characters and subtly trims very long words.
 */
fun posterWordScales(words: List<String>): List<Float> {
    if (words.isEmpty()) return emptyList()
    val emphasizeIdx =
        words
            .withIndex()
            .filter { it.value.length >= 3 }
            .minByOrNull { it.value.length }
            ?.index
    return words.mapIndexed { idx, w ->
        when {
            idx == emphasizeIdx -> 1.28f
            w.length >= 11 -> 0.78f
            w.length >= 9 -> 0.88f
            else -> 1.0f
        }
    }
}

@Composable
fun ReChordPosterLyricBanner(
    lyricLine: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    lyricScale: Float = 1.0f,
) {
    val clampedScale = lyricScale.coerceIn(0.85f, 1.35f)
    Box(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        AnimatedContent(
            targetState = lyricLine,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "rcPosterLyric",
        ) { line ->
            if (line.isBlank()) return@AnimatedContent
            val words = line.trim().split(Regex("\\s+"))
            val scales = posterWordScales(words)
            val styled =
                buildAnnotatedString {
                    words.forEachIndexed { idx, w ->
                        val scale = scales.getOrElse(idx) { 1f }
                        withStyle(
                            SpanStyle(
                                fontSize = (22f * scale * clampedScale).sp,
                                fontWeight = if (scale > 1.1f) FontWeight.Black else FontWeight.Bold,
                                color = if (scale > 1.1f) accentColor else Color.White.copy(alpha = 0.94f),
                            ),
                        ) {
                            append(w)
                        }
                        if (idx < words.lastIndex) append(" ")
                    }
                }
            Text(
                text = styled,
                lineHeight = 1.04.em,
                letterSpacing = (-0.03).em,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style =
                    androidx.compose.ui.text.TextStyle(
                        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
                    ),
            )
        }
    }
}
