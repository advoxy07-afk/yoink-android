/*
 * Tape deck reel-to-reel skin inspired by ReChord (GPL-3.0).
 * https://github.com/dabestakoh/ReChord
 */
package com.yoink.downloader.ui.player

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import coil.compose.AsyncImage
import kotlin.math.roundToInt

/**
 * ReChord-style brushed aluminum reel-to-reel tape deck stage.
 * Both reels turn continuously at constant linear tape speed (emptier reel spins faster),
 * with brown magnetic tape transferring from the supply spool to the take-up spool.
 */
@Composable
fun TapeDeckStage(
    artworkUrl: String?,
    isPlaying: Boolean,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    var topAngle by remember { mutableFloatStateOf(0f) }
    var bottomAngle by remember { mutableFloatStateOf(28f) }

    LaunchedEffect(isPlaying, clampedProgress) {
        if (!isPlaying) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withInfiniteAnimationFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = (nanos - lastNanos) / 1_000_000_000f
                    val topSpeed = 30f + 22f * clampedProgress
                    val bottomSpeed = 30f + 22f * (1f - clampedProgress)
                    topAngle = (topAngle + dt * topSpeed) % 360f
                    bottomAngle = (bottomAngle + dt * bottomSpeed) % 360f
                }
                lastNanos = nanos
            }
        }
    }

    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }

        val reelRadius = minOf(wPx * 0.44f, hPx * 0.30f)
        val topCenter = Offset(x = wPx * 0.78f, y = hPx * 0.25f)
        val bottomCenter = Offset(x = wPx * 0.19f, y = hPx * 0.67f)
        val hubRadius = reelRadius * 0.33f
        val coreRadius = reelRadius * 0.44f
        val fullTapeRadius = reelRadius * 0.90f

        val topTapeRadius = coreRadius + (fullTapeRadius - coreRadius) * (1f - clampedProgress * 0.85f)
        val bottomTapeRadius = coreRadius + (fullTapeRadius - coreRadius) * (0.15f + clampedProgress * 0.85f)

        val rollerA = Offset(wPx * 0.36f, hPx * 0.13f)
        val headCenter = Offset(wPx * 0.29f, hPx * 0.27f)
        val rollerB = Offset(wPx * 0.23f, hPx * 0.37f)
        val rollerC = Offset(wPx * 0.08f, hPx * 0.42f)

        Canvas(modifier = Modifier.fillMaxSize()) {
            // Threaded magnetic tape strip behind rollers and reels
            val tapePath = Path().apply {
                moveTo(topCenter.x, topCenter.y - topTapeRadius)
                lineTo(rollerA.x, rollerA.y - 12f)
                lineTo(headCenter.x - 14f, headCenter.y - 18f)
                lineTo(headCenter.x - 16f, headCenter.y + 20f)
                lineTo(rollerB.x - 12f, rollerB.y)
                lineTo(rollerC.x, rollerC.y - 10f)
                lineTo(bottomCenter.x - bottomTapeRadius * 0.85f, bottomCenter.y - bottomTapeRadius * 0.45f)
            }
            drawPath(
                path = tapePath,
                color = Color(0xFF7B5030),
                style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                path = tapePath,
                color = Color(0xFFC59365).copy(alpha = 0.55f),
                style = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )

            // Tape head housing
            rotate(degrees = 12f, pivot = headCenter) {
                drawRoundRect(
                    color = Color(0xFF1F232C),
                    topLeft = Offset(headCenter.x - 28f, headCenter.y - 34f),
                    size = Size(54f, 68f),
                    cornerRadius = CornerRadius(10f, 10f),
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFD8DEE9), Color(0xFF8892A2), Color(0xFFC9D1DF))
                    ),
                    topLeft = Offset(headCenter.x - 20f, headCenter.y - 22f),
                    size = Size(34f, 44f),
                    cornerRadius = CornerRadius(6f, 6f),
                )
            }

            // Status LED indicator
            val ledPos = Offset(headCenter.x + 12f, headCenter.y - 54f)
            val ledColor = if (isPlaying) Color(0xFF34D399) else Color(0xFFF87171)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ledColor.copy(alpha = 0.65f), Color.Transparent),
                    center = ledPos,
                    radius = 24f,
                ),
                radius = 24f,
                center = ledPos,
            )
            drawCircle(color = ledColor, radius = 6.5f, center = ledPos)

            // Pinch rollers
            listOf(rollerA, rollerB, rollerC).forEach { pos ->
                drawPinchRoller(pos)
            }

            // Draw both aluminum reels with wound magnetic tape
            drawAluminumReel(topCenter, reelRadius, coreRadius, topTapeRadius, topAngle)
            drawAluminumReel(bottomCenter, reelRadius, coreRadius, bottomTapeRadius, bottomAngle)
        }

        // Circular album artwork mounted cleanly inside the top reel hub
        val hubSizeDp = with(density) { (hubRadius * 2f).toDp() }
        val hubLeft = (topCenter.x - hubRadius).roundToInt()
        val hubTop = (topCenter.y - hubRadius).roundToInt()
        Box(
            modifier = Modifier
                .offset { IntOffset(hubLeft, hubTop) }
                .size(hubSizeDp)
                .graphicsLayer { rotationZ = topAngle }
                .clip(CircleShape),
        ) {
            if (!artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = "Reel hub artwork",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Tiny center spindle pins over both reels
        Canvas(modifier = Modifier.fillMaxSize()) {
            listOf(topCenter, bottomCenter).forEach { c ->
                drawCircle(color = Color(0xFF14161D), radius = reelRadius * 0.055f, center = c)
                drawCircle(color = Color(0xFFE5EAF2), radius = reelRadius * 0.032f, center = c)
            }
        }
    }
}

private fun DrawScope.drawPinchRoller(center: Offset) {
    drawCircle(color = Color.Black.copy(alpha = 0.45f), radius = 22f, center = Offset(center.x + 2f, center.y + 4f))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFE5EAF2), Color(0xFF7D8696)),
            center = Offset(center.x - 4f, center.y - 4f),
            radius = 24f,
        ),
        radius = 19f,
        center = center,
    )
    drawCircle(color = Color(0xFF1C1F27), radius = 6f, center = center)
}

private fun DrawScope.drawAluminumReel(
    center: Offset,
    radius: Float,
    coreRadius: Float,
    tapeRadius: Float,
    angleDeg: Float,
) {
    // Drop shadow
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent),
            center = Offset(center.x + 8f, center.y + 14f),
            radius = radius * 1.07f,
        ),
        radius = radius * 1.07f,
        center = Offset(center.x + 8f, center.y + 14f),
    )

    // Backplate dark recess
    drawCircle(color = Color(0xFF0A0B0F), radius = radius * 0.96f, center = center)

    // Wound brown magnetic tape rings
    val rings = 22
    for (i in 0 until rings) {
        val t = i / (rings - 1f)
        val rr = coreRadius + (tapeRadius - coreRadius) * t
        val shade = if (i % 3 == 0) Color(0xFF6B4729) else if (i % 2 == 0) Color(0xFF422915) else Color(0xFF2B1A0D)
        drawCircle(
            color = shade,
            radius = rr,
            center = center,
            style = Stroke(width = (tapeRadius - coreRadius).coerceAtLeast(1f) / rings + 1.5f),
        )
    }

    // Copper-brown outer rim edge
    drawCircle(
        color = Color(0xFF8C6239).copy(alpha = 0.65f),
        radius = coreRadius,
        center = center,
        style = Stroke(width = 4f),
    )

    // Rotating 3-spoke brushed aluminum flange
    rotate(degrees = angleDeg, pivot = center) {
        val metalBrush = Brush.sweepGradient(
            0.00f to Color(0xFFDDE3EE),
            0.16f to Color(0xFF8E96A4),
            0.33f to Color(0xFFE7ECF5),
            0.50f to Color(0xFF7B8392),
            0.66f to Color(0xFFDFE5F0),
            0.83f to Color(0xFF8891A0),
            1.00f to Color(0xFFDDE3EE),
            center = center,
        )
        val outerRingRect = Rect(
            left = center.x - radius * 0.96f,
            top = center.y - radius * 0.96f,
            right = center.x + radius * 0.96f,
            bottom = center.y + radius * 0.96f,
        )
        // 3 radial metallic spokes
        for (spoke in 0 until 3) {
            val baseAngle = spoke * 120f
            val path = Path().apply {
                arcTo(outerRingRect, baseAngle - 22f, 44f, forceMoveTo = true)
                val innerRect = Rect(
                    left = center.x - radius * 0.37f,
                    top = center.y - radius * 0.37f,
                    right = center.x + radius * 0.37f,
                    bottom = center.y + radius * 0.37f,
                )
                arcTo(innerRect, baseAngle + 22f, -44f, forceMoveTo = false)
                close()
            }
            drawPath(path = path, brush = metalBrush)
            drawPath(
                path = path,
                color = Color.White.copy(alpha = 0.35f),
                style = Stroke(width = 1.6f),
            )
        }
        // Machined outer lip
        drawCircle(
            brush = metalBrush,
            radius = radius * 0.97f,
            center = center,
            style = Stroke(width = radius * 0.055f),
        )
        // Center machined metallic hub
        drawCircle(
            brush = metalBrush,
            radius = radius * 0.37f,
            center = center,
        )
    }
}
