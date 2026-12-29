/*
 * Authentic ReChord grooved vinyl record stage with stationary anisotropic sheen,
 * selectable wax finishes, rotating center artwork label, and drag-to-scrub pivoting tonearm.
 * Inspired by dabestakoh/ReChord (GPL-3.0) & Mochy Music by @realidkroo (GPL-3.0).
 */
package io.github.aedev.flow.ui.components.musicplayer.rechord

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import coil3.compose.AsyncImage
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ReChordVinylStage(
    artworkUrl: String?,
    accentTint: Color,
    finish: ReChordVinylFinish,
    isPlaying: Boolean,
    progress: Float,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    rpm: ReChordVinylRpm = ReChordVinylRpm.RPM_33,
    sheenEnabled: Boolean = true,
    tonearmAutoLift: Boolean = true,
) {
    var discAngle by remember { mutableFloatStateOf(0f) }
    var isScrubbing by remember { mutableStateOf(false) }

    LaunchedEffect(isPlaying, isScrubbing, rpm) {
        if (!isPlaying || isScrubbing) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withInfiniteAnimationFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = (nanos - lastNanos) / 1_000_000_000f
                    discAngle = (discAngle + dt * rpm.degPerSec) % 360f
                }
                lastNanos = nanos
            }
        }
    }

    val armActive by animateFloatAsState(
        targetValue = if (!tonearmAutoLift || (isPlaying && !isScrubbing)) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 125f),
        label = "rcTonearm",
    )

    val (vinylBase, vinylHighlight) =
        remember(finish, accentTint) {
            when (finish) {
                ReChordVinylFinish.BLACK -> Color(0xFF0E1014) to Color(0xFF474E57)
                ReChordVinylFinish.ALBUM -> lerp(Color(0xFF101316), accentTint, 0.34f) to lerp(Color(0xFF4A5058), accentTint, 0.60f)
                ReChordVinylFinish.GOLD -> Color(0xFF8A6B22) to Color(0xFFF3D27A)
                ReChordVinylFinish.RUBY -> Color(0xFF561020) to Color(0xFFD64564)
                ReChordVinylFinish.COBALT -> Color(0xFF12274D) to Color(0xFF5B93E8)
                ReChordVinylFinish.CREAM -> Color(0xFFD8CEB8) to Color(0xFFFFFAF0)
            }
        }

    val density = LocalDensity.current

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val frac = ((offset.x / size.width.toFloat()) - 0.12f) / 0.76f
                        onSeekFraction(frac.coerceIn(0f, 1f))
                    }
                }.pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { isScrubbing = true },
                        onDragEnd = { isScrubbing = false },
                        onDragCancel = { isScrubbing = false },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val frac = ((change.position.x / size.width.toFloat()) - 0.12f) / 0.76f
                            onSeekFraction(frac.coerceIn(0f, 1f))
                        },
                    )
                },
    ) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }

        val radius = minOf(wPx * 0.66f, hPx * 0.48f)
        val center = Offset(x = wPx * 0.16f, y = hPx * 0.50f)
        val labelRadius = radius * 0.46f

        val pivot = Offset(x = wPx * 0.87f, y = hPx * 0.13f)
        val reach = radius * 1.28f
        val dist = (center - pivot).getDistance().coerceAtLeast(1f)
        val towardCenter = atan2(center.y - pivot.y, center.x - pivot.x)

        val outerGroove = radius * 0.94f
        val innerGroove = radius * 0.52f
        val groove = outerGroove + (innerGroove - outerGroove) * progress.coerceIn(0f, 1f)
        val cosVal = ((reach * reach + dist * dist - groove * groove) / (2f * reach * dist)).coerceIn(-1f, 1f)
        val playAngleDeg = ((towardCenter - acos(cosVal)) * 180.0 / PI).toFloat()
        val parkAngleDeg = playAngleDeg - 26f
        val armAngleDeg = parkAngleDeg + (playAngleDeg - parkAngleDeg) * armActive

        val labelSizeDp = with(density) { (labelRadius * 2f).toDp() }
        val labelLeftPx = (center.x - labelRadius).roundToInt()
        val labelTopPx = (center.y - labelRadius).roundToInt()

        // Base wax disc + drop shadow
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.68f), Color.Transparent),
                        center = Offset(center.x + 12f, center.y + 18f),
                        radius = radius * 1.09f,
                    ),
                radius = radius * 1.09f,
                center = Offset(center.x + 12f, center.y + 18f),
            )
            drawCircle(color = vinylBase, radius = radius, center = center)

            // Stationary anisotropic specular sheen lobes (real turntable lighting doesn't spin with wax).
            if (sheenEnabled) {
                drawCircle(
                    brush =
                        Brush.sweepGradient(
                            0.00f to Color.Transparent,
                            0.10f to vinylHighlight.copy(alpha = 0.36f),
                            0.20f to Color.Transparent,
                            0.34f to Color.Black.copy(alpha = 0.24f),
                            0.48f to Color.Transparent,
                            0.62f to vinylHighlight.copy(alpha = 0.42f),
                            0.72f to Color.Transparent,
                            0.84f to vinylHighlight.copy(alpha = 0.20f),
                            1.00f to Color.Transparent,
                            center = center,
                        ),
                    radius = radius * 0.985f,
                    center = center,
                )
            }

            // Machined track-band modulation & concentric dead-band rings
            val grooveCount = 30
            for (i in 0 until grooveCount) {
                val t = i / (grooveCount - 1f)
                val gr = innerGroove + (outerGroove - innerGroove) * t
                val bandMod = 0.5f + 0.5f * sin(t * 14f)
                val deadBand = i in listOf(6, 13, 19, 24)
                drawCircle(
                    color =
                        when {
                            deadBand -> Color.Black.copy(alpha = 0.38f)
                            i % 2 == 0 -> Color.White.copy(alpha = 0.06f + 0.09f * bandMod)
                            else -> Color.Black.copy(alpha = 0.20f)
                        },
                    radius = gr,
                    center = center,
                    style = Stroke(width = if (deadBand) 3.4f else 1.2f),
                )
            }

            // Crisp outer rim sheen
            drawCircle(
                color = Color.White.copy(alpha = 0.24f),
                radius = radius - 1.5f,
                center = center,
                style = Stroke(width = 2.6f),
            )
        }

        // Rotating center album-art label
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = "Vinyl center label",
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .offset { IntOffset(labelLeftPx, labelTopPx) }
                        .size(labelSizeDp)
                        .graphicsLayer { rotationZ = discAngle }
                        .clip(CircleShape),
            )
        }

        // Center spindle cap + pivoting metallic tonearm
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(color = Color.White.copy(alpha = 0.32f), radius = labelRadius, center = center, style = Stroke(width = 2f))
            drawCircle(color = Color(0xFF0A0B0F), radius = radius * 0.036f, center = center)
            drawCircle(color = Color(0xFFDDE2E8), radius = radius * 0.020f, center = center)

            // Tonearm mount base
            drawRoundRect(
                color = Color(0xFF0C0E13),
                topLeft = Offset(pivot.x - 36f, pivot.y - 34f),
                size = Size(72f, 118f),
                cornerRadius = CornerRadius(36f, 36f),
            )
            drawCircle(color = Color(0xFF282D38), radius = 32f, center = pivot)
            drawCircle(color = Color(0xFFCDD3DD), radius = 19f, center = pivot)
            drawCircle(color = Color(0xFF555B66), radius = 8f, center = pivot)

            rotate(degrees = armAngleDeg, pivot = pivot) {
                val armPath =
                    Path().apply {
                        moveTo(pivot.x - 28f, pivot.y)
                        lineTo(pivot.x + reach * 0.78f, pivot.y)
                        lineTo(pivot.x + reach, pivot.y + 18f)
                    }
                drawPath(
                    path = armPath,
                    color = Color.Black.copy(alpha = 0.45f),
                    style = Stroke(width = 16f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = armPath,
                    brush =
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFFF0F3F8), Color(0xFF9AA3B2), Color(0xFFD8DEE9)),
                            startY = pivot.y - 8f,
                            endY = pivot.y + 24f,
                        ),
                    style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawRoundRect(
                    color = Color(0xFFB8C0CC),
                    topLeft = Offset(pivot.x - 58f, pivot.y - 16f),
                    size = Size(34f, 32f),
                    cornerRadius = CornerRadius(6f, 6f),
                )
                rotate(degrees = 14f, pivot = Offset(pivot.x + reach, pivot.y + 18f)) {
                    drawRoundRect(
                        color = Color(0xFF14161D),
                        topLeft = Offset(pivot.x + reach - 12f, pivot.y + 2f),
                        size = Size(58f, 32f),
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                    drawCircle(color = Color(0xFFD8DEE9), radius = 3.2f, center = Offset(pivot.x + reach + 18f, pivot.y + 11f))
                    drawCircle(color = Color(0xFFD8DEE9), radius = 3.2f, center = Offset(pivot.x + reach + 18f, pivot.y + 25f))
                }
            }
        }
    }
}
