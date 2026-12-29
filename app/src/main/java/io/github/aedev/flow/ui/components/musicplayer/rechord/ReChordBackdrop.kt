/*
 * Smootherstep 4-blob mesh gradient & artwork-derived backdrop inspired by ReChord (GPL-3.0).
 * Drifts smoothly on open/track change and settles to avoid continuous GPU drain.
 */
package io.github.aedev.flow.ui.components.musicplayer.rechord

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

private fun smootherStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

private fun tuneBlob(color: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(
        android.graphics.Color.argb(
            255,
            (color.red * 255).toInt(),
            (color.green * 255).toInt(),
            (color.blue * 255).toInt(),
        ),
        hsv,
    )
    hsv[1] = hsv[1].coerceIn(0.30f, 0.78f)
    hsv[2] = hsv[2].coerceIn(0.28f, 0.62f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private fun darken(
    color: Color,
    factor: Float,
): Color = Color(color.red * factor, color.green * factor, color.blue * factor, 1f)

@Composable
fun ReChordBackdrop(
    colors: ReChordArtworkColors,
    style: ReChordBackdropStyle,
    trackKey: Any?,
    modifier: Modifier = Modifier,
) {
    if (style == ReChordBackdropStyle.SOLID) {
        val base by animateColorAsState(darken(colors.dominant, 0.16f), tween(500), label = "rcSolidBg")
        Canvas(modifier = modifier.fillMaxSize().background(base)) {
            drawRect(
                brush =
                    Brush.verticalGradient(
                        colors = listOf(base.copy(alpha = 0.85f), Color(0xFF07080C)),
                    ),
            )
        }
        return
    }

    val tuned = remember(colors.mesh) { (colors.mesh + DefaultReChordMesh).take(4).map(::tuneBlob) }
    val baseColor by animateColorAsState(
        targetValue = darken(tuned.first(), if (style == ReChordBackdropStyle.MESH) 0.24f else 0.30f),
        animationSpec = tween(1000, easing = FastOutSlowInEasing),
        label = "rcMeshBase",
    )

    val phase = remember { Animatable(0f) }
    LaunchedEffect(trackKey, style) {
        phase.animateTo(
            targetValue = phase.value + 1.15f,
            animationSpec = tween(durationMillis = 6500, easing = FastOutSlowInEasing),
        )
    }

    val blurDp = if (style == ReChordBackdropStyle.MESH) 64.dp else 48.dp

    Canvas(
        modifier =
            modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer {
                    scaleX = 1.28f
                    scaleY = 1.28f
                }.background(baseColor)
                .blur(blurDp),
    ) {
        val anchors =
            if (style == ReChordBackdropStyle.MESH) {
                listOf(Offset(0.18f, 0.78f), Offset(0.84f, 0.72f), Offset(0.74f, 0.22f), Offset(0.22f, 0.24f))
            } else {
                listOf(Offset(0.20f, 0.24f), Offset(0.82f, 0.18f), Offset(0.76f, 0.80f), Offset(0.24f, 0.76f))
            }
        val speeds = listOf(1f, -0.75f, 0.85f, -1.1f)
        val drift = phase.value
        val radius = size.maxDimension * (if (style == ReChordBackdropStyle.MESH) 0.70f else 0.62f)

        tuned.forEachIndexed { idx, c ->
            val anchor = anchors[idx]
            val center =
                Offset(
                    x = (anchor.x + 0.13f * cos(drift * speeds[idx] + idx * 1.7f)) * size.width,
                    y = (anchor.y + 0.13f * sin(drift * speeds[idx] * 0.9f + idx * 2.3f)) * size.height,
                )
            val stops =
                Array(9) { i ->
                    val t = i / 8f
                    t to c.copy(alpha = 0.88f * (1f - smootherStep(t)))
                }
            drawCircle(
                brush = Brush.radialGradient(colorStops = stops, center = center, radius = radius),
                radius = radius,
                center = center,
            )
        }

        // Readability scrim so white Apple-style typography stays sharp over bright artwork.
        drawRect(
            brush =
                Brush.verticalGradient(
                    colors =
                        listOf(
                            Color.Black.copy(alpha = 0.16f),
                            Color.Black.copy(alpha = 0.34f),
                            Color.Black.copy(alpha = 0.58f),
                        ),
                ),
        )
    }
}
