/*
 * ReChord dual-spool cassette Tape Deck stage driven by live playback state and progress.
 * Inspired by dabestakoh/ReChord (GPL-3.0).
 */
package io.github.aedev.flow.ui.components.musicplayer.rechord

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ReChordTapeDeckStage(
    title: String,
    accentColor: Color,
    isPlaying: Boolean,
    progress: Float,
    modifier: Modifier = Modifier,
    shell: ReChordTapeShell = ReChordTapeShell.OBSIDIAN,
    spoolStyle: ReChordTapeSpoolStyle = ReChordTapeSpoolStyle.CLASSIC_6,
) {
    var spoolAngle by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withInfiniteAnimationFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = (nanos - lastNanos) / 1_000_000_000f
                    spoolAngle = (spoolAngle + dt * 110f) % 360f
                }
                lastNanos = nanos
            }
        }
    }

    val shellColors =
        remember(shell) {
            when (shell) {
                ReChordTapeShell.OBSIDIAN -> listOf(Color(0xFF282B34), Color(0xFF13151B), Color(0xFF0E1015))
                ReChordTapeShell.SMOKE_CLEAR -> listOf(Color(0x66454C5E), Color(0x661F2430), Color(0x7712151E))
                ReChordTapeShell.CREAM_RETRO -> listOf(Color(0xFFE8DFCE), Color(0xFFD5C8B2), Color(0xFFC2B49A))
                ReChordTapeShell.YOINK_LAVENDER -> listOf(Color(0xFF4B3D6B), Color(0xFF2A2142), Color(0xFF1B152C))
            }
        }

    val p = progress.coerceIn(0f, 1f)

    Box(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().aspectRatio(1.58f)) {
            val w = size.width
            val h = size.height

            // Outer cassette shell
            drawRoundRect(
                brush = Brush.verticalGradient(colors = shellColors),
                topLeft = Offset.Zero,
                size = size,
                cornerRadius = CornerRadius(w * 0.055f, w * 0.055f),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = if (shell == ReChordTapeShell.CREAM_RETRO) 0.42f else 0.14f),
                topLeft = Offset(1.5f, 1.5f),
                size = Size(w - 3f, h - 3f),
                cornerRadius = CornerRadius(w * 0.055f, w * 0.055f),
                style = Stroke(width = 2f),
            )

            // Colored label stripe
            drawRoundRect(
                brush =
                    Brush.horizontalGradient(
                        colors = listOf(accentColor.copy(alpha = 0.85f), accentColor.copy(alpha = 0.45f)),
                    ),
                topLeft = Offset(w * 0.07f, h * 0.09f),
                size = Size(w * 0.86f, h * 0.16f),
                cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
            )

            // Recessed smoke-glass window
            val winLeft = w * 0.12f
            val winTop = h * 0.33f
            val winW = w * 0.76f
            val winH = h * 0.36f
            drawRoundRect(
                color = Color(0xFF07080B),
                topLeft = Offset(winLeft, winTop),
                size = Size(winW, winH),
                cornerRadius = CornerRadius(w * 0.025f, w * 0.025f),
            )

            // Supply (left) & take-up (right) reels shifting tape thickness with playback progress
            val leftCenter = Offset(w * 0.30f, winTop + winH / 2f)
            val rightCenter = Offset(w * 0.70f, winTop + winH / 2f)
            val hubRadius = winH * 0.24f
            val maxTape = winH * 0.44f
            val leftTape = hubRadius + (maxTape - hubRadius) * (1f - p)
            val rightTape = hubRadius + (maxTape - hubRadius) * p

            drawCircle(color = Color(0xFF2B2118), radius = leftTape, center = leftCenter)
            drawCircle(color = Color(0xFF2B2118), radius = rightTape, center = rightCenter)

            val hubTint = if (spoolStyle == ReChordTapeSpoolStyle.CHROME_3) Color(0xFFE5EAF2) else Color(0xFFD8DCE4)
            val teeth = spoolStyle.toothCount
            val stepDeg = 360.0 / teeth
            listOf(leftCenter, rightCenter).forEach { c ->
                drawCircle(color = hubTint, radius = hubRadius, center = c)
                drawCircle(color = Color(0xFF101217), radius = hubRadius * 0.56f, center = c)
                rotate(degrees = spoolAngle, pivot = c) {
                    for (tooth in 0 until teeth) {
                        val a = tooth * stepDeg * PI / 180.0
                        drawLine(
                            color = hubTint,
                            start = Offset(c.x + (hubRadius * 0.45f * cos(a)).toFloat(), c.y + (hubRadius * 0.45f * sin(a)).toFloat()),
                            end = Offset(c.x + (hubRadius * 0.74f * cos(a)).toFloat(), c.y + (hubRadius * 0.74f * sin(a)).toFloat()),
                            strokeWidth = if (teeth <= 3) 6.5f else 4.5f,
                        )
                    }
                }
            }

            // Corner screws
            listOf(
                Offset(w * 0.05f, h * 0.08f),
                Offset(w * 0.95f, h * 0.08f),
                Offset(w * 0.05f, h * 0.92f),
                Offset(w * 0.95f, h * 0.92f),
            ).forEach { s ->
                drawCircle(color = Color(0xFF6B7280), radius = w * 0.018f, center = s)
                drawCircle(color = Color(0xFF1F242D), radius = w * 0.008f, center = s)
            }

            // Bottom trapezoid head gate + subtle progress bar
            drawRoundRect(
                color = Color(0xFF1B1E26),
                topLeft = Offset(w * 0.22f, h * 0.78f),
                size = Size(w * 0.56f, h * 0.14f),
                cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
            )
            drawRoundRect(
                color = accentColor.copy(alpha = 0.25f),
                topLeft = Offset(w * 0.26f, h * 0.84f),
                size = Size(w * 0.48f, h * 0.025f),
                cornerRadius = CornerRadius(4f, 4f),
            )
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(w * 0.26f, h * 0.84f),
                size = Size(w * 0.48f * p, h * 0.025f),
                cornerRadius = CornerRadius(4f, 4f),
            )
        }
    }
}
