/*
 * Adapted from BitChord (https://github.com/TeamBitChord/BitChord)
 * ThinSlider.kt — GPL-3.0 License.
 */
package com.music.bitchord.ui.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * BitChord's signature slim pill scrubber / volume bar.
 * Expands gracefully from [idleHeight] to [activeHeight] while dragged, handles both
 * taps and drags inside a single pointer loop, and shows a subtle shimmer while [loading].
 */
@Composable
fun BitChordThinSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: () -> Unit = {},
    idleHeight: Dp = 6.dp,
    activeHeight: Dp = 10.dp,
    loading: Boolean = false,
    activeColor: Color = Color.White.copy(alpha = 0.92f),
    inactiveColor: Color = Color.White.copy(alpha = 0.24f),
) {
    var dragging by remember { mutableStateOf(false) }
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinish by rememberUpdatedState(onValueChangeFinished)

    val barHeight by animateDpAsState(
        targetValue = if (dragging) activeHeight else idleHeight,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "thinSliderHeight",
    )
    val fillAlpha by animateFloatAsState(
        targetValue = if (loading) 0.35f else 1f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "thinSliderLoadingAlpha",
    )

    val shimmerShift =
        if (loading) {
            val inf = rememberInfiniteTransition(label = "thinSliderShimmer")
            inf.animateFloat(
                initialValue = -0.35f,
                targetValue = 1.35f,
                animationSpec = infiniteRepeatable(tween(1150, easing = LinearEasing), RepeatMode.Restart),
                label = "shimmerOffset",
            ).value
        } else {
            -1f
        }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(activeHeight + 22.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        dragging = true
                        latestOnChange((down.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            if (change.positionChanged()) {
                                latestOnChange((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                                change.consume()
                            }
                        }
                        dragging = false
                        latestOnFinish()
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(barHeight),
        ) {
            val r = size.height / 2f
            val corner = CornerRadius(r, r)
            // Track background
            drawRoundRect(
                color = inactiveColor,
                cornerRadius = corner,
            )
            // Filled elapsed bar
            val fraction = value.coerceIn(0f, 1f)
            val fillWidth = size.width * fraction
            if (fillWidth > 0.5f) {
                clipRect(right = fillWidth) {
                    drawRoundRect(
                        color = activeColor.copy(alpha = activeColor.alpha * fillAlpha),
                        size = Size(size.width, size.height),
                        cornerRadius = corner,
                    )
                }
            }
            // Subtle shimmer sweep while buffering
            if (loading && shimmerShift >= -0.35f) {
                val centerX = size.width * shimmerShift
                val band = size.width * 0.28f
                drawRoundRect(
                    brush =
                        Brush.horizontalGradient(
                            colors =
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.55f),
                                    Color.Transparent,
                                ),
                            startX = centerX - band,
                            endX = centerX + band,
                        ),
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = corner,
                )
            }
        }
    }
}
