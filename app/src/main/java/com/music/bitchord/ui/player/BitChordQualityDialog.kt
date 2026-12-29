/*
 * BitChord-style honest Signal Path & Audio Quality inspection sheet for Yoink.
 * Displays the actual delivered Media3 audio Format, active source, output device,
 * DSP/EQ processing status, and honest bit-perfect verdict.
 */
package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aedev.flow.player.audio.fidelity.AudioFidelityReport

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BitChordQualityDialog(
    report: AudioFidelityReport,
    onOpenEqualizer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = if (report.tier.isLossless) Color(0xFF94E2D5) else BitChordTokens.YoinkLavender

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF14141D),
        contentColor = Color.White,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f))
                            .border(0.8.dp, accent.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = report.tier.label,
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Actual delivered Media3 signal path",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 12.5.sp,
                    )
                }
            }

            // Signal chain summary card
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1D1D2A))
                        .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SignalRow("Source", report.sourceName)
                SignalRow("Codec", report.codecLabel)
                SignalRow("Container", report.containerLabel)
                SignalRow("Sample Rate", report.sampleRateLabel)
                SignalRow("Bit Depth", report.bitDepthLabel)
                SignalRow("Bitrate", report.bitrateLabel)
                SignalRow("Channels", report.channelLabel)
                SignalRow("Output Device", report.outputDeviceName)
                SignalRow("FFmpeg Decoder", if (report.ffmpegDecoderAvailable) "Active (ALAC/AC-4/TrueHD/DTS)" else "Unavailable (Platform only)")
                SignalRow("ReplayGain", report.replayGainLabel)
            }

            // Honest bit-perfect verdict
            val verdictColor = if (report.isVerifiedBitPerfect) Color(0xFFA6E3A1) else Color(0xFFF9E2AF)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(verdictColor.copy(alpha = 0.10f))
                        .border(0.7.dp, verdictColor.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (report.isVerifiedBitPerfect) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                        contentDescription = null,
                        tint = verdictColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = report.bitPerfectVerdict,
                        color = verdictColor,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                report.blockers.forEach { reason ->
                    Text(
                        text = "• $reason",
                        color = Color.White.copy(alpha = 0.74f),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenEqualizer()
                    },
                ) {
                    Text("Open Equalizer", color = BitChordTokens.YoinkLavender, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onDismiss) {
                    Text("Done", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun SignalRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.58f),
            fontSize = 13.sp,
        )
        Text(
            text = value,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
