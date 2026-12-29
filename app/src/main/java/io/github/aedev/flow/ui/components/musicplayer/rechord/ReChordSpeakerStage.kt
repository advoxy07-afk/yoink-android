/*
 * ReChord studio monitor Speaker driver cone stage with smooth playback-reactive pulse.
 * Inspired by dabestakoh/ReChord (GPL-3.0).
 */
package io.github.aedev.flow.ui.components.musicplayer.rechord

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

@Composable
fun ReChordSpeakerStage(
    artworkUrl: String?,
    accentColor: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    cone: ReChordSpeakerCone = ReChordSpeakerCone.GRAPHITE,
    excursion: Float = 1.0f,
) {
    val clampedExcursion = excursion.coerceIn(0.4f, 1.6f)
    val transition = rememberInfiniteTransition(label = "rcSpeaker")
    val pulse by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.0f + (0.045f * clampedExcursion),
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "rcConePulse",
    )
    val scale = if (isPlaying) pulse else 1.0f
    val coneColors =
        when (cone) {
            ReChordSpeakerCone.GRAPHITE -> listOf(Color(0xFF2E3340), Color(0xFF12141A))
            ReChordSpeakerCone.KEVLAR -> listOf(Color(0xFFE7C74B), Color(0xFF7D6715))
            ReChordSpeakerCone.STUDIO_WHITE -> listOf(Color(0xFFF3F4F6), Color(0xFFCBD2DC))
            ReChordSpeakerCone.ALBUM_TINT -> listOf(accentColor.copy(alpha = 0.80f), Color(0xFF14161D))
        }

    Box(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
        ) {
            val r = size.minDimension / 2f
            val c = center

            // Outer ambient glow ring
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = if (isPlaying) 0.34f else 0.14f), Color.Transparent),
                        center = c,
                        radius = r,
                    ),
                radius = r,
                center = c,
            )

            // Brushed frame bezel
            drawCircle(color = Color(0xFF14161D), radius = r * 0.90f, center = c)
            drawCircle(color = Color.White.copy(alpha = 0.16f), radius = r * 0.90f, center = c, style = Stroke(width = 3f))

            // Thick ribbed rubber surround
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF0A0B0F), Color(0xFF282D38), Color(0xFF0A0B0F)),
                        center = c,
                        radius = r * 0.80f,
                    ),
                radius = r * 0.80f,
                center = c,
            )
            // Accent woofer ring
            drawCircle(
                color = accentColor.copy(alpha = if (isPlaying) 0.72f else 0.30f),
                radius = r * 0.68f,
                center = c,
                style = Stroke(width = 4f),
            )
            // Inner cone dish
            drawCircle(
                brush = Brush.radialGradient(colors = coneColors, center = c, radius = r * 0.66f),
                radius = r * 0.66f,
                center = c,
            )
        }

        // Artwork dust cap in the center of the cone
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = "Speaker center artwork",
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .size(116.dp)
                        .graphicsLayer {
                            scaleX = scale * 1.015f
                            scaleY = scale * 1.015f
                        }.clip(CircleShape),
            )
        }
    }
}
