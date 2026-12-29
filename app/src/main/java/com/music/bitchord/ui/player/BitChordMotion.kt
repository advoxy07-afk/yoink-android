/*
 * Shared BitChord tokens and small UI atoms used across Music Home, Mini-Player,
 * Full-Screen Player, and Synchronized Lyrics.
 * Adapted from BitChord (https://github.com/TeamBitChord/BitChord) — GPL-3.0 License.
 */
package com.music.bitchord.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

object BitChordTokens {
    val PureBlack = Color(0xFF000000)
    val SurfaceDark = Color(0xFF141418)
    val SurfaceGlass = Color(0xFF1C1C22)
    val GlassRim = Color.White.copy(alpha = 0.12f)
    val SubtleBorder = Color.White.copy(alpha = 0.08f)
    val YoinkPurple = Color(0xFFA259FF)
    val YoinkLavender = Color(0xFFD6A8FF)
    val InkPrimary = Color.White
    val InkSecondary = Color.White.copy(alpha = 0.65f)
    val InkTertiary = Color.White.copy(alpha = 0.42f)
    val PageGutter = 20.dp
}

fun Modifier.bitChordThumbnailBorder(shape: Shape): Modifier =
    border(0.5.dp, BitChordTokens.SubtleBorder, shape)

@Composable
fun BitChordExplicitBadge(
    tint: Color = Color.White.copy(alpha = 0.65f),
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .size(15.dp)
                .clip(RoundedCornerShape(3.5.dp))
                .background(tint),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "E",
            color = Color(0xFF121216),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 9.5.sp,
        )
    }
}

@Composable
fun BitChordPlayingBars(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
) {
    val inf = rememberInfiniteTransition(label = "playingBars")
    val b1 by inf.animateFloat(0.32f, 1f, infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse), label = "b1")
    val b2 by inf.animateFloat(0.95f, 0.28f, infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse), label = "b2")
    val b3 by inf.animateFloat(0.45f, 0.92f, infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse), label = "b3")
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 6.dp, vertical = 5.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            listOf(b1, b2, b3).forEach { h ->
                Box(
                    Modifier
                        .width(3.dp)
                        .height((14f * h).dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(color),
                )
            }
        }
    }
}

fun formatBitChordTime(ms: Long): String {
    val totalSeconds = (abs(ms) / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

fun formatBitChordRemaining(positionMs: Long, durationMs: Long): String {
    if (durationMs <= 0L) return "-0:00"
    val rem = (durationMs - positionMs).coerceAtLeast(0L)
    return "-${formatBitChordTime(rem)}"
}
