/*
 * Yoink Immersive Lock Screen Settings.
 * Designed to match the OLED black card aesthetic with iOS-green switches,
 * the segmented Large/Compact clock picker, Yoink-branded quick-access buttons,
 * overlay permission handling, and a collapsible Advanced Customization section.
 */
package io.github.aedev.flow.ui.screens.lockscreen

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.aedev.flow.data.local.PlayerPreferences
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val LsBackground = Color(0xFF000000)
private val LsCardSurface = Color(0xFF1C1C1E)
private val LsSegmentTrack = Color(0xFF2C2C2E)
private val LsSegmentActive = Color(0xFF636366)
private val LsSwitchGreen = Color(0xFF30D158)
private val LsSwitchOff = Color(0xFF39393D)
private val LsDivider = Color.White.copy(alpha = 0.08f)
private val LsTextPrimary = Color(0xFFF5F5F7)
private val LsTextSecondary = Color(0xFF98989F)
private val LsWarningBg = Color(0xFF2A2116)
private val LsWarningAccent = Color(0xFFFFB454)

@Composable
fun LockScreenSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playerPrefs = remember(context) { PlayerPreferences(context.applicationContext) }

    LaunchedEffect(Unit) { LockScreenPrefs.ensureLoaded(context) }
    val settings by LockScreenPrefs.settings.collectAsState()

    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var advancedExpanded by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        canDrawOverlays = Settings.canDrawOverlays(context)
        onPauseOrDispose {}
    }

    val overlayPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            canDrawOverlays = Settings.canDrawOverlays(context)
            if (canDrawOverlays) {
                LockScreenPrefs.update(context) { it.copy(enabled = true) }
                scope.launch { playerPrefs.setLockScreenPlayer(true) }
            }
        }

    fun requestOverlayPermission() {
        runCatching {
            overlayPermissionLauncher.launch(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
            )
        }
    }

    fun setLockScreenEnabled(enabled: Boolean) {
        if (enabled && !canDrawOverlays) {
            requestOverlayPermission()
            return
        }
        LockScreenPrefs.update(context) { it.copy(enabled = enabled) }
        scope.launch { playerPrefs.setLockScreenPlayer(enabled) }
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(LsBackground)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        // Circular back arrow (matches Screenshot 2 header)
        Box(
            modifier =
                Modifier
                    .padding(start = 16.dp, top = 10.dp, bottom = 6.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(LsCardSurface)
                    .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "Back",
                tint = LsTextPrimary,
                modifier = Modifier.size(28.dp),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(
                    text = "Lock Screen",
                    color = LsTextPrimary,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.8).sp,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
                )
            }

            // Overlay permission notice if enabled without grant
            if (settings.enabled && !canDrawOverlays) {
                item {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(LsWarningBg)
                                .clickable(onClick = ::requestOverlayPermission)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Permission needed",
                                color = LsWarningAccent,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Grant \"Display over other apps\" so Android allows the player to open when the screen turns off.",
                                color = LsTextPrimary.copy(alpha = 0.80f),
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open settings",
                            tint = LsWarningAccent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Primary card — exact 7 rows matching Screenshot 2
            item {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(LsCardSurface),
                ) {
                    LockScreenToggleRow(
                        icon = Icons.Rounded.Lock,
                        title = "Lock screen player",
                        subtitle = "Shows the song full screen over the lock screen while music plays. Swipe up to unlock",
                        checked = settings.enabled && canDrawOverlays,
                        onCheckedChange = ::setLockScreenEnabled,
                    )
                    LsRowDivider()
                    LockScreenToggleRow(
                        icon = Icons.Rounded.PlayCircleOutline,
                        title = "Show while paused",
                        subtitle = "Also appears when a song is paused, not only while music plays",
                        checked = settings.showWhilePaused,
                        onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(showWhilePaused = v) } },
                    )
                    LsRowDivider()
                    // Clock style selector with full-width segmented pill
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = LsTextPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Clock",
                                    color = LsTextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "A compact line beside the date, or the large clock above the artwork",
                                    color = LsTextSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        SegmentedPill(
                            options = LockScreenClockStyle.entries,
                            selected = settings.clockStyle,
                            label = { it.label },
                            onSelect = { style -> LockScreenPrefs.update(context) { it.copy(clockStyle = style) } },
                        )
                    }
                    LsRowDivider()
                    LockScreenToggleRow(
                        icon = Icons.Rounded.DirectionsRun,
                        title = "Animated artwork",
                        subtitle = "Plays Canvas and motion covers on the lock screen. Spotify Canvas fills the screen",
                        checked = settings.animatedArtwork,
                        onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(animatedArtwork = v) } },
                    )
                    LsRowDivider()
                    LockScreenToggleRow(
                        icon = Icons.Rounded.OpenInFull,
                        title = "Tall artwork",
                        subtitle = "Crops still covers to a tall 3:4 frame instead of a square",
                        checked = settings.tallArtwork,
                        onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(tallArtwork = v) } },
                    )
                    LsRowDivider()
                    LockScreenToggleRow(
                        icon = Icons.Rounded.TouchApp,
                        title = "Flashlight and Yoink buttons",
                        subtitle = "The two round buttons under the player: the flashlight, and one that unlocks into the app",
                        checked = settings.showQuickButtons,
                        onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(showQuickButtons = v) } },
                    )
                    LsRowDivider()
                    LockScreenToggleRow(
                        icon = Icons.Rounded.WbSunny,
                        title = "Keep screen awake",
                        subtitle = "Stops the screen timing out while the player shows. Uses more battery",
                        checked = settings.keepScreenAwake,
                        onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(keepScreenAwake = v) } },
                    )
                }
            }

            // Calm security & unlock explanation footer (exact tone of Screenshot 2)
            item {
                Text(
                    text = "The player stands over your phone's own lock screen rather than replacing it, so your PIN, pattern and fingerprint still guard the phone. Swipe up or press Back to reach it.",
                    color = LsTextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.5.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }

            // Collapsible Advanced Customization subsection (keeps main page uncluttered)
            item {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(LsCardSurface),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { advancedExpanded = !advancedExpanded }
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = LsTextPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Advanced customization",
                                color = LsTextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Blur, darkness, saturation, lyrics, gestures & ambient display",
                                color = LsTextSecondary,
                                fontSize = 12.5.sp,
                            )
                        }
                        Icon(
                            imageVector = if (advancedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (advancedExpanded) "Collapse" else "Expand",
                            tint = LsTextSecondary,
                        )
                    }

                    AnimatedVisibility(
                        visible = advancedExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            LsRowDivider()
                            SimpleToggleRow(
                                title = "Dynamic artwork blur",
                                subtitle = "Softly blurs the album-derived backdrop",
                                checked = settings.artworkBlur,
                                onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(artworkBlur = v) } },
                            )
                            LsRowDivider()
                            LsSliderRow(
                                title = "Background darkness",
                                valueLabel = "${(settings.backgroundDarkness * 100f).roundToInt()}%",
                                value = settings.backgroundDarkness,
                                range = LockScreenLogic.MIN_DARKNESS..LockScreenLogic.MAX_DARKNESS,
                                onValueChange = { v -> LockScreenPrefs.update(context) { it.copy(backgroundDarkness = v) } },
                            )
                            LsRowDivider()
                            LsSliderRow(
                                title = "Artwork saturation",
                                valueLabel = "${(settings.artworkSaturation * 100f).roundToInt()}%",
                                value = settings.artworkSaturation,
                                range = LockScreenLogic.MIN_SATURATION..LockScreenLogic.MAX_SATURATION,
                                onValueChange = { v -> LockScreenPrefs.update(context) { it.copy(artworkSaturation = v) } },
                            )
                            LsRowDivider()
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    text = "Clock appearance",
                                    color = LsTextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.height(10.dp))
                                SegmentedPill(
                                    options = LockScreenClockFont.entries,
                                    selected = settings.clockFont,
                                    label = { it.label },
                                    onSelect = { font -> LockScreenPrefs.update(context) { it.copy(clockFont = font) } },
                                )
                            }
                            LsRowDivider()
                            SimpleToggleRow(
                                title = "Artwork-tinted date",
                                subtitle = "Colors the date beside the clock using the current cover",
                                checked = settings.accentDateTint,
                                onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(accentDateTint = v) } },
                            )
                            LsRowDivider()
                            SimpleToggleRow(
                                title = "Lock-screen lyrics",
                                subtitle = "Shows the synced lyric line preview and lyrics button",
                                checked = settings.showLyrics,
                                onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(showLyrics = v) } },
                            )
                            LsRowDivider()
                            SimpleToggleRow(
                                title = "Gesture controls",
                                subtitle = "Swipe artwork left or right to skip, double-tap to play or pause",
                                checked = settings.gestureControls,
                                onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(gestureControls = v) } },
                            )
                            LsRowDivider()
                            SimpleToggleRow(
                                title = "Show playback controls",
                                subtitle = "Display favorite, skip, play/pause and lyrics buttons",
                                checked = settings.showPlaybackControls,
                                onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(showPlaybackControls = v) } },
                            )
                            LsRowDivider()
                            SimpleToggleRow(
                                title = "Show song information",
                                subtitle = "Display track title and artist inside the player card",
                                checked = settings.showSongInfo,
                                onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(showSongInfo = v) } },
                            )
                            LsRowDivider()
                            SimpleToggleRow(
                                title = "Automatic artwork transitions",
                                subtitle = "Crossfades backdrop and cover art when changing tracks",
                                checked = settings.autoArtworkTransitions,
                                onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(autoArtworkTransitions = v) } },
                            )
                            LsRowDivider()
                            SimpleToggleRow(
                                title = "Reduced animation mode",
                                subtitle = "Minimizes transitions and pauses motion covers",
                                checked = settings.reducedAnimations,
                                onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(reducedAnimations = v) } },
                                leadingIcon = Icons.Rounded.Animation,
                            )
                            LsRowDivider()
                            SimpleToggleRow(
                                title = "Ambient display mode",
                                subtitle = "Uses pure OLED black with minimal muted text",
                                checked = settings.ambientDisplay,
                                onCheckedChange = { v -> LockScreenPrefs.update(context) { it.copy(ambientDisplay = v) } },
                            )
                            LsRowDivider()
                            Text(
                                text = "Reset advanced options",
                                color = Color(0xFFFF6B6B),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable { LockScreenPrefs.resetAdvanced(context) }
                                        .padding(vertical = 15.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LockScreenToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = LsTextPrimary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = LsTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = LsTextSecondary,
                fontSize = 13.sp,
                lineHeight = 17.sp,
            )
        }
        Spacer(Modifier.width(12.dp))
        IosGreenSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SimpleToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    leadingIcon: ImageVector? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = LsTextPrimary.copy(alpha = 0.85f),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = LsTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                color = LsTextSecondary,
                fontSize = 12.5.sp,
                lineHeight = 16.5.sp,
            )
        }
        Spacer(Modifier.width(12.dp))
        IosGreenSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun IosGreenSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors =
            SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = LsSwitchGreen,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = LsSwitchOff,
                uncheckedBorderColor = Color.Transparent,
            ),
    )
}

@Composable
private fun <T> SegmentedPill(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(LsSegmentTrack)
                .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) LsSegmentActive else Color.Transparent,
                label = "segmentPillBg",
            )
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(15.dp))
                        .background(bgColor)
                        .clickable { onSelect(option) }
                        .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(option),
                    color = if (isSelected) Color.White else LsTextPrimary.copy(alpha = 0.78f),
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun LsSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = LsTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = valueLabel,
                color = LsSwitchGreen,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors =
                SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = LsSwitchGreen,
                    inactiveTrackColor = LsSegmentTrack,
                ),
        )
    }
}

@Composable
private fun LsRowDivider() {
    HorizontalDivider(
        color = LsDivider,
        thickness = 0.5.dp,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}
