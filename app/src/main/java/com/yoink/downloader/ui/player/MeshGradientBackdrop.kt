/*
 * Mesh gradient backdrop inspired by ReChord / BitChord (GPL-3.0).
 * https://github.com/dabestakoh/ReChord
 */
package com.yoink.downloader.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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

private fun darkenForBackdrop(color: Color, factor: Float = 0.28f): Color = Color(
    red = color.red * factor,
    green = color.green * factor,
    blue = color.blue * factor,
    alpha = 1f,
)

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
    hsv[1] = hsv[1].coerceIn(0.28f, 0.78f)
    hsv[2] = hsv[2].coerceIn(0.30f, 0.62f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/**
 * ReChord-style 4-blob smootherstep radial mesh gradient derived from album artwork.
 * Drifts smoothly on track change and settles cleanly to avoid continuous GPU drain.
 */
@Composable
fun MeshGradientBackdrop(
    colors: List<Color>,
    trackKey: Any?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (!enabled) {
        Canvas(modifier = modifier.fillMaxSize().background(Color(0xFF08090D))) {}
        return
    }

    val fallback = listOf(
        Color(0xFF3A1C71),
        Color(0xFF6B4EFF),
        Color(0xFF2B5876),
        Color(0xFF1F1638),
    )
    val tuned = remember(colors) {
        (colors + fallback).take(4).map { tuneBlob(it) }
    }

    val animated = tuned.mapIndexed { idx, color ->
        animateColorAsState(
            targetValue = color,
            animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            label = "meshSlot$idx",
        )
    }
    val baseColor = animateColorAsState(
        targetValue = darkenForBackdrop(tuned.first(), 0.28f),
        animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
        label = "meshBase",
    )

    val phase = remember { Animatable(0f) }
    LaunchedEffect(trackKey) {
        phase.animateTo(
            targetValue = phase.value + 1.1f,
            animationSpec = tween(durationMillis = 7000, easing = FastOutSlowInEasing),
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .graphicsLayer {
                scaleX = 1.28f
                scaleY = 1.28f
            }
            .background(baseColor.value)
            .blur(56.dp),
    ) {
        val anchors = listOf(
            Offset(0.20f, 0.24f),
            Offset(0.82f, 0.18f),
            Offset(0.76f, 0.80f),
            Offset(0.24f, 0.76f),
        )
        val speeds = listOf(1f, -0.7f, 0.85f, -1.15f)
        val drift = phase.value
        val radius = size.maxDimension * 0.65f

        animated.forEachIndexed { idx, colorState ->
            val anchor = anchors[idx]
            val c = colorState.value
            val center = Offset(
                x = (anchor.x + 0.14f * cos(drift * speeds[idx] + idx * 1.7f)) * size.width,
                y = (anchor.y + 0.14f * sin(drift * speeds[idx] * 0.9f + idx * 2.3f)) * size.height,
            )
            val stops = Array(9) { i ->
                val t = i / 8f
                t to c.copy(alpha = 0.86f * (1f - smootherStep(t)))
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = stops,
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }

        // Readability scrim matching ReChord so crisp white typography pops over bright art.
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.12f),
                    Color.Black.copy(alpha = 0.34f),
                    Color.Black.copy(alpha = 0.56f),
                ),
            ),
        )
    }
}
