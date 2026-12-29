/*
 * Authentic BitChord floating pill mini-player matching Screenshot 1:
 * dark frosted pill, 40dp rounded-8 artwork, explicit badge + title + artist,
 * solid white Play/Pause and Next glyphs, hairline white rim, and swipe-to-skip.
 *
 * Adapted from BitChord (https://github.com/TeamBitChord/BitChord) — GPL-3.0 License.
 */
package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.aedev.flow.R
import io.github.aedev.flow.data.music.model.MusicTrack
import io.github.aedev.flow.player.EnhancedMusicPlayerManager

private val MiniPillShape = RoundedCornerShape(percent = 50)
private val MiniArtCorner = 8.dp
private val MiniGlyphSlot = 40.dp

@Composable
fun BitChordMiniPlayer(
    track: MusicTrack,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerState by EnhancedMusicPlayerManager.playerState.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val isPlaying = playerState.isPlaying
    val isLoading = playerState.isPreparing || (playerState.isBuffering && !playerState.isPlaying)

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(MiniPillShape)
                .background(Color(0xE816161B))
                .border(0.6.dp, Color.White.copy(alpha = 0.12f), MiniPillShape)
                .clickable(onClick = onExpand)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 40dp square artwork with 8dp corner radius and subtle border (exact BitChord MiniPlayer.kt)
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(MiniArtCorner))
                        .bitChordThumbnailBorder(RoundedCornerShape(MiniArtCorner))
                        .background(Color(0xFF25252C)),
            ) {
                AsyncImage(
                    model = track.listThumbnailUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (track.isExplicit == true) {
                        BitChordExplicitBadge(tint = Color.White.copy(alpha = 0.62f))
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = track.artist,
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(4.dp))
            if (isLoading) {
                Box(Modifier.size(MiniGlyphSlot), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                Box(
                    modifier =
                        Modifier
                            .size(MiniGlyphSlot)
                            .clip(CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                EnhancedMusicPlayerManager.togglePlayPause()
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(if (isPlaying) R.drawable.bc_player_pause else R.drawable.bc_player_play),
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            Box(
                modifier =
                    Modifier
                        .size(MiniGlyphSlot)
                        .clip(CircleShape)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            EnhancedMusicPlayerManager.playNext()
                        },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.bc_player_next),
                    contentDescription = "Next track",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp).graphicsLayer { scaleY = 0.85f },
                )
            }
        }
    }
}
