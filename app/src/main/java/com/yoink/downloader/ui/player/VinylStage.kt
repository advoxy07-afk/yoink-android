/*
 * Vinyl skin architecture inspired by ReChord (GPL-3.0) & Mochy Music by @realidkroo (GPL-3.0).
 * https://github.com/dabestakoh/ReChord
 */
package com.yoink.downloader.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.roundToInt

/**
 * ReChord-style close-up grooved vinyl record anchored off-left with artwork center label,
 * rotating anisotropic sheen, and inverse-kinematics pivoting tonearm.
 */
@Composable
fun VinylStage(
    artworkUrl: String?,
    accentTint: Color,
    isPlaying: Boolean,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    var discAngle by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withInfiniteAnimationFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = (nanos - lastNanos) / 1_000_000_000f
                    discAngle = (discAngle + dt * 36f) % 360f
                }
                lastNanos = nanos
            }
        }
    }

    val armActiveTarget = if (isPlaying) 1f else 0f
    val armActive by animateFloatAsState(
        targetValue = armActiveTarget,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 120f),
        label = "tonearmEngagement",
    )

    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }

        val radius = minOf(wPx * 0.66f, hPx * 0.49f)
        val center = Offset(x = wPx * 0.14f, y = hPx * 0.49f)
        val labelRadius = radius * 0.50f

        val pivot = Offset(x = wPx * 0.88f, y = hPx * 0.13f)
        val reach = radius * 1.32f
        val dist = (center - pivot).getDistance().coerceAtLeast(1f)
        val towardCenter = atan2(center.y - pivot.y, center.x - pivot.x)

        val outerGroove = radius * 0.94f
        val innerGroove = radius * 0.56f
        val groove = outerGroove + (innerGroove - outerGroove) * progress.coerceIn(0f, 1f)
        val cosVal = ((reach * reach + dist * dist - groove * groove) / (2f * reach * dist))
            .coerceIn(-1f, 1f)
        val playAngleDeg = ((towardCenter - acos(cosVal)) * 180.0 / PI).toFloat()
        val parkAngleDeg = playAngleDeg - 26f
        val armAngleDeg = parkAngleDeg + (playAngleDeg - parkAngleDeg) * armActive

        val vinylBase = remember(accentTint) {
            lerp(Color(0xFF101316), accentTint, 0.24f)
        }
        val vinylHighlight = remember(accentTint) {
            lerp(Color(0xFF3E454C), accentTint, 0.50f)
        }

        // Rotating album-art center label positioned cleanly behind the spindle & tonearm
        val labelSizeDp = with(density) { (labelRadius * 2f).toDp() }
        val labelLeftPx = (center.x - labelRadius).roundToInt()
        val labelTopPx = (center.y - labelRadius).roundToInt()

        Canvas(modifier = Modifier.fillMaxSize()) {
            // Soft disc drop shadow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                    center = Offset(center.x + 10f, center.y + 18f),
                    radius = radius * 1.07f,
                ),
                radius = radius * 1.07f,
                center = Offset(center.x + 10f, center.y + 18f),
            )

            // Main vinyl body
            drawCircle(
                color = vinylBase,
                radius = radius,
                center = center,
            )

            // Rotating sheen cones & concentric grooves
            rotate(degrees = discAngle * 0.25f, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        0.00f to Color.Transparent,
                        0.08f to vinylHighlight.copy(alpha = 0.30f),
                        0.16f to Color.Transparent,
                        0.45f to Color.Transparent,
                        0.56f to vinylHighlight.copy(alpha = 0.36f),
                        0.66f to Color.Transparent,
                        0.84f to vinylHighlight.copy(alpha = 0.18f),
                        1.00f to Color.Transparent,
                        center = center,
                    ),
                    radius = radius * 0.985f,
                    center = center,
                )
            }

            // Concentric machined vinyl grooves
            val grooveCount = 26
            for (i in 0 until grooveCount) {
                val t = i / (grooveCount - 1f)
                val gr = innerGroove + (outerGroove - innerGroove) * t
                val alpha = if (i % 5 == 0) 0.18f else 0.08f
                drawCircle(
                    color = if (i % 2 == 0) Color.White.copy(alpha = alpha) else Color.Black.copy(alpha = 0.22f),
                    radius = gr,
                    center = center,
                    style = Stroke(width = if (i % 5 == 0) 2.2f else 1.2f),
                )
            }

            // Subtle crisp outer rim highlight
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = radius - 1.5f,
                center = center,
                style = Stroke(width = 2.5f),
            )
        }

        // Circular rotating album artwork label
        Box(
            modifier = Modifier
                .offset { IntOffset(labelLeftPx, labelTopPx) }
                .size(labelSizeDp)
                .graphicsLayer { rotationZ = discAngle }
                .clip(CircleShape),
        ) {
            if (!artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = "Vinyl label",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Center spindle cap + pivoting metallic tonearm rendered on top
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Center spindle hole
            drawCircle(
                color = Color(0xFF0A0B0F),
                radius = radius * 0.036f,
                center = center,
            )
            drawCircle(
                color = Color(0xFFDDE2E8),
                radius = radius * 0.020f,
                center = center,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.30f),
                radius = labelRadius,
                center = center,
                style = Stroke(width = 2f),
            )

            // Tonearm mount base
            drawRoundRect(
                color = Color(0xFF0C0E13),
                topLeft = Offset(pivot.x - 36f, pivot.y - 34f),
                size = Size(72f, 118f),
                cornerRadius = CornerRadius(36f, 36f),
            )
            drawCircle(
                color = Color(0xFF282D38),
                radius = 32f,
                center = pivot,
            )
            drawCircle(
                color = Color(0xFFCDD3DD),
                radius = 19f,
                center = pivot,
            )
            drawCircle(
                color = Color(0xFF555B66),
                radius = 8f,
                center = pivot,
            )

            // Pivoting S-bend metallic tonearm
            rotate(degrees = armAngleDeg, pivot = pivot) {
                val armPath = Path().apply {
                    moveTo(pivot.x - 28f, pivot.y)
                    lineTo(pivot.x + reach * 0.78f, pivot.y)
                    lineTo(pivot.x + reach, pivot.y + 18f)
                }
                // Arm shadow
                drawPath(
                    path = armPath,
                    color = Color.Black.copy(alpha = 0.45f),
                    style = Stroke(width = 16f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                // Brushed aluminum tube
                drawPath(
                    path = armPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFF0F3F8), Color(0xFF9AA3B2), Color(0xFFD8DEE9)),
                        startY = pivot.y - 8f,
                        endY = pivot.y + 24f,
                    ),
                    style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                // Counterweight cylinder
                drawRoundRect(
                    color = Color(0xFFB8C0CC),
                    topLeft = Offset(pivot.x - 58f, pivot.y - 16f),
                    size = Size(34f, 32f),
                    cornerRadius = CornerRadius(6f, 6f),
                )
                // Headshell cartridge
                rotate(degrees = 14f, pivot = Offset(pivot.x + reach, pivot.y + 18f)) {
                    drawRoundRect(
                        color = Color(0xFF14161D),
                        topLeft = Offset(pivot.x + reach - 12f, pivot.y + 2f),
                        size = Size(58f, 32f),
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                    // Stylus rivets
                    drawCircle(
                        color = Color(0xFFD8DEE9),
                        radius = 3.2f,
                        center = Offset(pivot.x + reach + 18f, pivot.y + 11f),
                    )
                    drawCircle(
                        color = Color(0xFFD8DEE9),
                        radius = 3.2f,
                        center = Offset(pivot.x + reach + 18f, pivot.y + 25f),
                    )
                }
            }
        }
    }
}
