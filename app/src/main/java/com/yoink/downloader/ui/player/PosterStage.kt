/*
 * Poster skin with curved arc seek bar inspired by ReChord (GPL-3.0) & Mochy Music by @realidkroo (GPL-3.0).
 * https://github.com/dabestakoh/ReChord
 */
package com.yoink.downloader.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.yoink.downloader.core.Formatters

/**
 * Clips the top artwork cleanly along ReChord's signature sweeping upward arc.
 */
class PosterArcShape(private val leftYFraction: Float = 0.96f, private val rightYFraction: Float = 0.72f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path().apply {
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

/**
 * Full-bleed top poster artwork + interactive curved arc seek bar hugging the bottom contour.
 */
@Composable
fun PosterArtworkArc(
    artworkUrl: String?,
    progress: Float,
    durationMs: Long,
    positionMs: Long,
    accentColor: Color,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val leftY = 0.95f
    val rightY = 0.69f

    Box(modifier = modifier.fillMaxWidth()) {
        // Clipped edge-to-edge artwork
        AsyncImage(
            model = artworkUrl,
            contentDescription = "Poster artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    shape = PosterArcShape(leftY, rightY)
                    clip = true
                },
        )

        // Interactive curved seek bar hugging the bottom edge
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        onSeekFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        onSeekFraction((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                },
        ) {
            val fullPath = Path().apply {
                moveTo(0f, size.height * leftY)
                quadraticTo(
                    size.width * 0.52f,
                    size.height * (leftY - 0.01f),
                    size.width,
                    size.height * rightY,
                )
            }
            // Background track
            drawPath(
                path = fullPath,
                color = Color.White.copy(alpha = 0.24f),
                style = Stroke(width = 9f, cap = StrokeCap.Round),
            )
            // Active progress segment extracted cleanly with PathMeasure
            val measure = PathMeasure()
            measure.setPath(fullPath, false)
            val segPath = Path()
            val stopDist = measure.length * progress.coerceIn(0f, 1f)
            if (stopDist > 1f) {
                measure.getSegment(0f, stopDist, segPath, startWithMoveTo = true)
                drawPath(
                    path = segPath,
                    color = accentColor,
                    style = Stroke(width = 10.5f, cap = StrokeCap.Round),
                )
                val head = measure.getPosition(stopDist)
                drawCircle(
                    color = Color.White,
                    radius = 9f,
                    center = head,
                )
            }
        }
    }
}

/**
 * Formats elapsed / remaining timestamps cleanly like ReChord's Poster skin.
 */
fun formatRemaining(positionMs: Long, durationMs: Long): String {
    if (durationMs <= 0L) return "-0:00"
    val remSec = ((durationMs - positionMs).coerceAtLeast(0L) / 1000L).toInt()
    return "-${Formatters.formatDuration(remSec)}"
}
