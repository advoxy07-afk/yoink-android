/*
 * Yoink Performance Centre UI.
 * Exposes genuine hardware-detected Display.Mode refresh rates, 3 performance
 * profiles (Smoothness, Balanced, Battery Saver), optional background-work
 * control (playback/downloads/notifications always stay protected), and real
 * Window.OnFrameMetricsAvailableListener jank diagnostics.
 */
package io.github.aedev.flow.performance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.player.BitChordTokens
import java.util.Locale

private val PerfBg = Color(0xFF0A0A0D)
private val PerfCard = Color(0xFF14141B)
private val PerfBorder = Color.White.copy(alpha = 0.08f)
private val PerfTextPrimary = Color(0xFFF5F5F7)
private val PerfTextSecondary = Color(0xFF9A9BA8)
private val PerfDivider = Color.White.copy(alpha = 0.06f)

@Composable
fun PerformanceScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(context) { PerformancePrefs.ensureLoaded(context) }

    val settings by PerformancePrefs.settings.collectAsState()
    val caps by PerformanceController.displayCapabilities.collectAsState()
    val diagnostics by PerformanceController.frameDiagnostics.collectAsState()

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(PerfBg)
                .padding(top = statusTop),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.09f))
                        .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = PerfTextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Performance Centre",
                    color = PerfTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                )
                Text(
                    text =
                        String.format(
                            Locale.US,
                            "Display reporting %.0f Hz",
                            caps.activeRefreshRateHz,
                        ),
                    color = PerfTextSecondary,
                    fontSize = 12.sp,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = navBottom + 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Profiles
            item {
                PerfSection(title = "PERFORMANCE PROFILE") {
                    PerformanceProfile.entries.forEachIndexed { idx, profile ->
                        if (idx > 0) PerfDividerRow()
                        val selected = settings.profile == profile
                        val icon =
                            when (profile) {
                                PerformanceProfile.SMOOTHNESS -> Icons.Rounded.Bolt
                                PerformanceProfile.BALANCED -> Icons.Rounded.Speed
                                PerformanceProfile.BATTERY_SAVER -> Icons.Rounded.BatterySaver
                            }
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { PerformanceController.applyProfile(context, profile) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selected) BitChordTokens.YoinkLavender else Color.White.copy(alpha = 0.08f),
                                        ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) Color(0xFF14141B) else PerfTextPrimary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.label,
                                    color = if (selected) BitChordTokens.YoinkLavender else PerfTextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = profile.subtitle,
                                    color = PerfTextSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                            Box(
                                modifier =
                                    Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) BitChordTokens.YoinkLavender else Color.Transparent)
                                        .border(
                                            1.5.dp,
                                            if (selected) BitChordTokens.YoinkLavender else Color.White.copy(alpha = 0.30f),
                                            CircleShape,
                                        ),
                            )
                        }
                    }
                }
            }

            // Refresh Rate
            item {
                PerfSection(title = "DISPLAY REFRESH RATE") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Preferred refresh rate",
                            color = PerfTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Requests a supported hardware display mode via Android WindowManager. System power-saver or OEM policies may still cap the rate.",
                            color = PerfTextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RefreshRateTarget.entries.forEach { target ->
                                val supported =
                                    PerformanceMath.isRefreshRateSupported(
                                        supportedModes = caps.supportedModes,
                                        target = target,
                                        currentWidthPx = caps.currentWidthPx,
                                        currentHeightPx = caps.currentHeightPx,
                                    )
                                val selected = settings.refreshRateTarget == target
                                Box(
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                when {
                                                    selected -> BitChordTokens.YoinkLavender
                                                    supported -> Color.White.copy(alpha = 0.08f)
                                                    else -> Color.White.copy(alpha = 0.03f)
                                                },
                                            ).clickable(enabled = supported || target == RefreshRateTarget.AUTO) {
                                                PerformanceController.setRefreshRateTarget(context, target)
                                            }.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = target.shortLabel,
                                        color =
                                            when {
                                                selected -> Color(0xFF14141B)
                                                supported -> PerfTextPrimary
                                                else -> PerfTextSecondary.copy(alpha = 0.45f)
                                            },
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        if (caps.supportedModes.isNotEmpty()) {
                            val distinctRates =
                                caps.supportedModes
                                    .filter { it.widthPx == caps.currentWidthPx && it.heightPx == caps.currentHeightPx }
                                    .ifEmpty { caps.supportedModes }
                                    .map { "${it.refreshRateHz.toInt()} Hz" }
                                    .distinct()
                                    .joinToString(" · ")
                            Text(
                                text = "Detected modes: $distinctRates",
                                color = PerfTextSecondary.copy(alpha = 0.8f),
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                }
            }

            // Background Activity Control
            item {
                PerfSection(title = "BATTERY & BACKGROUND ACTIVITY") {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    PerformanceController.setBackgroundOptionalWorkEnabled(
                                        context,
                                        !settings.backgroundOptionalWorkEnabled,
                                    )
                                }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Allow optional background activity",
                                color = PerfTextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "When off, optional ambient & UI refresh tasks pause while backgrounded to save battery. Music playback, active downloads, and notifications always stay protected.",
                                color = PerfTextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.backgroundOptionalWorkEnabled,
                            onCheckedChange = { PerformanceController.setBackgroundOptionalWorkEnabled(context, it) },
                            colors =
                                SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF121218),
                                    checkedTrackColor = BitChordTokens.YoinkLavender,
                                    uncheckedThumbColor = PerfTextPrimary.copy(alpha = 0.85f),
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                                    uncheckedBorderColor = Color.Transparent,
                                ),
                        )
                    }
                }
            }

            // Frame Metrics Diagnostics
            item {
                PerfSection(title = "FRAME DIAGNOSTICS") {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = diagnostics.isSupported) {
                                    PerformanceController.setFrameDiagnosticsEnabled(
                                        context,
                                        !settings.frameDiagnosticsEnabled,
                                    )
                                }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Measure real frame drops",
                                color = PerfTextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text =
                                    if (diagnostics.isSupported) {
                                        "Uses Android FrameMetrics while Yoink is open"
                                    } else {
                                        "Requires Android 7.0+ (FrameMetrics API)"
                                    },
                                color = PerfTextSecondary,
                                fontSize = 12.sp,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.frameDiagnosticsEnabled && diagnostics.isSupported,
                            enabled = diagnostics.isSupported,
                            onCheckedChange = { PerformanceController.setFrameDiagnosticsEnabled(context, it) },
                            colors =
                                SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF121218),
                                    checkedTrackColor = BitChordTokens.YoinkLavender,
                                    uncheckedThumbColor = PerfTextPrimary.copy(alpha = 0.85f),
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                                    uncheckedBorderColor = Color.Transparent,
                                ),
                        )
                    }
                    if (diagnostics.isSupported && (settings.frameDiagnosticsEnabled || diagnostics.totalFrames > 0L)) {
                        PerfDividerRow()
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MetricRow("Status", if (diagnostics.isMonitoring) "Measuring live" else "Paused")
                            MetricRow("Target frame budget", String.format(Locale.US, "%.2f ms", diagnostics.targetBudgetMs))
                            MetricRow("Frames measured", "${diagnostics.totalFrames}")
                            MetricRow(
                                "Janky frames (>110% budget)",
                                String.format(Locale.US, "%d (%.1f%%)", diagnostics.jankyFrames, diagnostics.jankPercent),
                            )
                            MetricRow("Last frame", String.format(Locale.US, "%.2f ms", diagnostics.lastFrameMs))
                            MetricRow("p95 frame time", String.format(Locale.US, "%.2f ms", diagnostics.p95FrameMs))
                            Box(
                                modifier =
                                    Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .clickable { PerformanceController.resetFrameDiagnostics() }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text("Reset counters", color = PerfTextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }

            // Reset
            item {
                PerfSection(title = "DEFAULTS") {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { PerformanceController.resetAll(context) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            tint = BitChordTokens.YoinkLavender,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Reset performance settings", color = PerfTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text("Returns to Balanced profile and Automatic refresh rate", color = PerfTextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PerfSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = PerfTextSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(PerfCard)
                    .border(0.75.dp, PerfBorder, RoundedCornerShape(16.dp)),
        ) {
            content()
        }
    }
}

@Composable
private fun PerfDividerRow() {
    HorizontalDivider(color = PerfDivider, thickness = 0.75.dp, modifier = Modifier.padding(start = 16.dp))
}

@Composable
private fun MetricRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = PerfTextSecondary, fontSize = 12.5.sp)
        Text(value, color = PerfTextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    }
}
