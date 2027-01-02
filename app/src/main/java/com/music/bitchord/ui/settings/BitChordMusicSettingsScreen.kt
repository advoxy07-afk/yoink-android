/*
 * Native BitChord Music & Lyrics Control Centre for Yoink.
 * Features live search, per-section resets, confirmation dialog on Reset All,
 * Performance Centre entry (hardware refresh rate, profiles & FrameMetrics),
 * live Sleep Timer control wired to Flow's existing SleepTimerManager,
 * ReplayGain controls, and Music Sources & Plugins shortcut.
 *
 * All Music preferences stay stored in "yoink_bitchord_music_prefs", completely
 * independent of Flow video preferences and Room schemas.
 *
 * Note: Styled with Yoink's native dark tokens. Ready to be restyled once
 * the user shares their Mochy / Rotty visual reference screenshot.
 */
package com.music.bitchord.ui.settings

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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.music.bitchord.ui.player.BitChordTokens
import io.github.aedev.flow.performance.PerformancePrefs
import io.github.aedev.flow.performance.PerformanceScreen
import io.github.aedev.flow.player.SleepTimerManager
import io.github.aedev.flow.player.audio.fidelity.ReplayGainMode
import io.github.aedev.flow.player.audio.fidelity.ReplayGainStore
import io.github.aedev.flow.ui.screens.lockscreen.LockScreenPrefs
import io.github.aedev.flow.ui.screens.lockscreen.LockScreenSettingsScreen
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private val SheetBg = Color(0xFF0A0A0D)
private val CardBg = Color(0xFF14141B)
private val CardBorder = Color.White.copy(alpha = 0.08f)
private val LabelPrimary = Color(0xFFF5F5F7)
private val LabelSecondary = Color(0xFF9A9BA8)
private val DividerColor = Color.White.copy(alpha = 0.06f)

@Composable
fun BitChordMusicSettingsScreen(
    onBack: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenEqualizer: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    LaunchedEffect(context) {
        BitChordMusicPrefs.ensureLoaded(context)
        ReplayGainStore.ensureLoaded(context)
        PerformancePrefs.ensureLoaded(context)
        LockScreenPrefs.ensureLoaded(context)
    }

    val prefs by BitChordMusicPrefs.settings.collectAsState()
    val perfSettings by PerformancePrefs.settings.collectAsState()
    val lockScreenSettings by LockScreenPrefs.settings.collectAsState()
    val replayGainMode by ReplayGainStore.mode.collectAsState()
    val replayGainPreamp by ReplayGainStore.preampDb.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var showPerformanceDialog by remember { mutableStateOf(false) }
    var showLockScreenDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    // Live ticker for sleep timer countdown badge
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(SleepTimerManager.isActive, SleepTimerManager.triggerTimeMs) {
        while (SleepTimerManager.isActive && SleepTimerManager.triggerTimeMs > 0L) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val sleepStatusLabel =
        when {
            !SleepTimerManager.isActive -> "Off"
            SleepTimerManager.pauseAtEndOfMedia -> "End of current track"
            SleepTimerManager.triggerTimeMs > 0L -> {
                val remSec = ((SleepTimerManager.triggerTimeMs - nowMs) / 1_000L).coerceAtLeast(0L)
                val min = remSec / 60L
                val sec = remSec % 60L
                String.format(Locale.US, "%d:%02d remaining", min, sec)
            }
            else -> "Active"
        }

    val q = searchQuery.trim().lowercase(Locale.ROOT)
    fun matches(vararg terms: String): Boolean = q.isEmpty() || terms.any { it.lowercase(Locale.ROOT).contains(q) }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(SheetBg)
                .padding(top = statusTop),
    ) {
        // Header bar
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
                    tint = LabelPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Music & Lyrics",
                    color = LabelPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                )
                Text(
                    text = "Independent of Flow video settings",
                    color = LabelSecondary,
                    fontSize = 12.sp,
                )
            }
        }

        // Inline search bar
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = LabelSecondary, modifier = Modifier.size(18.dp))
            BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                textStyle = TextStyle(color = LabelPrimary, fontSize = 14.sp),
                cursorBrush = SolidColor(BitChordTokens.YoinkLavender),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text("Search music, lyrics, performance…", color = LabelSecondary, fontSize = 13.5.sp)
                        }
                        inner()
                    }
                },
            )
            if (searchQuery.isNotEmpty()) {
                Box(
                    modifier =
                        Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable { searchQuery = "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = LabelPrimary, modifier = Modifier.size(13.dp))
                }
            }
        }

        val showLyricsSection =
            matches("lyrics", "auto-scroll", "word", "sweep", "blur", "text size", "font", "preview", "translation", "romanization", "screen")
        val showPlayerSection =
            matches("now playing", "player", "quality", "badge", "lossless", "volume", "blur", "screen", "backdrop", "dim")
        val showPerfSection =
            matches("performance", "refresh", "hz", "60", "90", "120", "battery", "background", "frame", "jank", "profile")
        val showLockScreenSection =
            matches("lock screen", "lock", "clock", "flashlight", "torch", "canvas", "tall artwork", "awake", "ambient", "paused")
        val showAudioSection =
            matches("audio", "replaygain", "preamp", "normalization", "source", "plugin", "qobuz", "jellyfin", "subsonic", "navidrome", "webdav", "equalizer", "eq", "sleep", "timer")
        val showDiscoverySection =
            matches("discovery", "library", "mood", "chips", "history", "recent", "external", "search")

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = navBottom + 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (showPerfSection || showLockScreenSection) {
                item {
                    SettingsSection(title = "DISPLAY & LOCK SCREEN") {
                        if (showLockScreenSection) {
                            ActionRow(
                                icon = Icons.Rounded.Lock,
                                title = "Lock Screen",
                                subtitle =
                                    if (lockScreenSettings.enabled) {
                                        "On · ${lockScreenSettings.clockStyle.label} clock · ${if (lockScreenSettings.tallArtwork) "3:4 tall" else "Square"} artwork"
                                    } else {
                                        "Full-screen player, clock, Canvas, flashlight & Yoink shortcuts"
                                    },
                                onClick = { showLockScreenDialog = true },
                            )
                        }
                        if (showLockScreenSection && showPerfSection) {
                            HorizontalDivider(color = DividerColor, modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        if (showPerfSection) {
                            ActionRow(
                                icon = Icons.Rounded.Speed,
                                title = "Performance Centre",
                                subtitle = "${perfSettings.profile.label} · Refresh rate: ${perfSettings.refreshRateTarget.shortLabel} · Frame diagnostics",
                                onClick = { showPerformanceDialog = true },
                            )
                        }
                    }
                }
            }

            if (showLyricsSection) {
                item {
                    SettingsSection(
                        title = "SYNCHRONIZED LYRICS",
                        onReset = {
                            val d = BitChordMusicSettings()
                            BitChordMusicPrefs.update(context) {
                                it.copy(
                                    lyricsAutoScroll = d.lyricsAutoScroll,
                                    lyricsWordByWord = d.lyricsWordByWord,
                                    lyricsSmoothSweep = d.lyricsSmoothSweep,
                                    lyricsBlurInactive = d.lyricsBlurInactive,
                                    lyricsFontScale = d.lyricsFontScale,
                                    lyricsShowPreviewStrip = d.lyricsShowPreviewStrip,
                                    lyricsDefaultTranslation = d.lyricsDefaultTranslation,
                                    lyricsDefaultRomanization = d.lyricsDefaultRomanization,
                                    keepScreenOnLyrics = d.keepScreenOnLyrics,
                                )
                            }
                        },
                    ) {
                        ToggleRow(
                            title = "Auto-scroll lyrics",
                            subtitle = "Keep the active lyric line centered during playback",
                            checked = prefs.lyricsAutoScroll,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(lyricsAutoScroll = v) } },
                        )
                        SettingsDivider()
                        ToggleRow(
                            title = "Word-by-word highlight",
                            subtitle = "Use word timestamps when provided by the lyric source",
                            checked = prefs.lyricsWordByWord,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(lyricsWordByWord = v) } },
                        )
                        SettingsDivider()
                        ToggleRow(
                            title = "Smooth continuous sweep",
                            subtitle = "Fluidly interpolate word lighting instead of snapping",
                            checked = prefs.lyricsSmoothSweep,
                            enabled = prefs.lyricsWordByWord,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(lyricsSmoothSweep = v) } },
                        )
                        SettingsDivider()
                        ToggleRow(
                            title = "Blur unfocused lines",
                            subtitle = "Apply subtle depth blur to past and upcoming lines",
                            checked = prefs.lyricsBlurInactive,
                            enabled = !prefs.reduceDynamicBlur,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(lyricsBlurInactive = v) } },
                        )
                        SettingsDivider()
                        SliderRow(
                            title = "Lyric text size",
                            valueLabel = "${(prefs.lyricsFontScale * 100f).roundToInt()}%",
                            value = prefs.lyricsFontScale,
                            range = BitChordMusicSettings.MIN_LYRICS_FONT_SCALE..BitChordMusicSettings.MAX_LYRICS_FONT_SCALE,
                            onValueChange = { v -> BitChordMusicPrefs.update(context) { it.copy(lyricsFontScale = v) } },
                        )
                        SettingsDivider()
                        ToggleRow(
                            title = "Show live lyric preview",
                            subtitle = "Display the active line strip beneath the song title",
                            checked = prefs.lyricsShowPreviewStrip,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(lyricsShowPreviewStrip = v) } },
                        )
                        SettingsDivider()
                        ToggleRow(
                            title = "Show translation by default",
                            subtitle = "Applied once per track when translation is available",
                            checked = prefs.lyricsDefaultTranslation,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(lyricsDefaultTranslation = v) } },
                        )
                        SettingsDivider()
                        ToggleRow(
                            title = "Show romanization by default",
                            subtitle = "Display Latin script transcription when available",
                            checked = prefs.lyricsDefaultRomanization,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(lyricsDefaultRomanization = v) } },
                        )
                        SettingsDivider()
                        ToggleRow(
                            title = "Keep screen on in lyrics",
                            subtitle = "Prevent the display from sleeping while reading lyrics",
                            checked = prefs.keepScreenOnLyrics,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(keepScreenOnLyrics = v) } },
                        )
                    }
                }
            }

            if (showPlayerSection) {
                item {
                    SettingsSection(
                        title = "NOW PLAYING",
                        onReset = {
                            val d = BitChordMusicSettings()
                            BitChordMusicPrefs.update(context) {
                                it.copy(
                                    backdropDimAlpha = d.backdropDimAlpha,
                                    lyricsBackdropDimAlpha = d.lyricsBackdropDimAlpha,
                                    reduceDynamicBlur = d.reduceDynamicBlur,
                                    showAudioFidelityBadge = d.showAudioFidelityBadge,
                                    showVolumeSlider = d.showVolumeSlider,
                                    keepScreenOnPlayer = d.keepScreenOnPlayer,
                                )
                            }
                        },
                    ) {
                        ToggleRow(
                            title = "Show audio quality badge",
                            subtitle = "Display the verified codec / lossless signal-path pill",
                            checked = prefs.showAudioFidelityBadge,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(showAudioFidelityBadge = v) } },
                        )
                        SettingsDivider()
                        ToggleRow(
                            title = "Show volume slider",
                            subtitle = "Display the hardware stream volume bar in the player",
                            checked = prefs.showVolumeSlider,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(showVolumeSlider = v) } },
                        )
                        SettingsDivider()
                        ToggleRow(
                            title = "Reduce dynamic blur",
                            subtitle = "Favor lighter compositing on lower-end GPUs",
                            checked = prefs.reduceDynamicBlur,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(reduceDynamicBlur = v) } },
                        )
                        SettingsDivider()
                        ToggleRow(
                            title = "Keep screen on in player",
                            subtitle = "Keep the display awake while Now Playing is visible",
                            checked = prefs.keepScreenOnPlayer,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(keepScreenOnPlayer = v) } },
                        )
                        SettingsDivider()
                        SliderRow(
                            title = "Player backdrop dim",
                            valueLabel = "${(prefs.backdropDimAlpha * 100f).roundToInt()}%",
                            value = prefs.backdropDimAlpha,
                            range = BitChordMusicSettings.MIN_BACKDROP_DIM..BitChordMusicSettings.MAX_BACKDROP_DIM,
                            onValueChange = { v -> BitChordMusicPrefs.update(context) { it.copy(backdropDimAlpha = v) } },
                        )
                        SettingsDivider()
                        SliderRow(
                            title = "Lyrics backdrop dim",
                            valueLabel = "${(prefs.lyricsBackdropDimAlpha * 100f).roundToInt()}%",
                            value = prefs.lyricsBackdropDimAlpha,
                            range = BitChordMusicSettings.MIN_LYRICS_BACKDROP_DIM..BitChordMusicSettings.MAX_LYRICS_BACKDROP_DIM,
                            onValueChange = { v -> BitChordMusicPrefs.update(context) { it.copy(lyricsBackdropDimAlpha = v) } },
                        )
                    }
                }
            }

            if (showAudioSection) {
                item {
                    SettingsSection(title = "AUDIO, SLEEP TIMER & SOURCES") {
                        ActionRow(
                            icon = Icons.Rounded.Bedtime,
                            title = "Sleep Timer",
                            subtitle = sleepStatusLabel,
                            onClick = { showSleepTimerDialog = true },
                        )
                        SettingsDivider()
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "ReplayGain normalization",
                                color = LabelPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "Applies to local & external tracks with ReplayGain tags",
                                color = LabelSecondary,
                                fontSize = 12.sp,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ReplayGainMode.entries.forEach { mode ->
                                    val selected = mode == replayGainMode
                                    Box(
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (selected) BitChordTokens.YoinkLavender else Color.White.copy(alpha = 0.08f))
                                                .clickable { ReplayGainStore.setMode(context, mode) }
                                                .padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = mode.label,
                                            color = if (selected) Color(0xFF14141B) else LabelPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                        SettingsDivider()
                        SliderRow(
                            title = "ReplayGain preamp",
                            valueLabel = String.format(Locale.US, "%+.1f dB", replayGainPreamp),
                            value = replayGainPreamp,
                            range = -12f..12f,
                            onValueChange = { db -> ReplayGainStore.setPreampDb(context, db) },
                        )
                        SettingsDivider()
                        ActionRow(
                            icon = Icons.Rounded.Extension,
                            title = "Music Sources & Plugins",
                            subtitle = "HTTP addons, Qobuz, Jellyfin, Subsonic/Navidrome, WebDAV",
                            onClick = onOpenSources,
                        )
                        if (onOpenEqualizer != null) {
                            SettingsDivider()
                            ActionRow(
                                icon = Icons.Rounded.GraphicEq,
                                title = "Equalizer",
                                subtitle = "Customize multi-band audio EQ",
                                onClick = onOpenEqualizer,
                            )
                        }
                    }
                }
            }

            if (showDiscoverySection) {
                item {
                    SettingsSection(
                        title = "DISCOVERY & LIBRARY",
                        onReset = {
                            val d = BitChordMusicSettings()
                            BitChordMusicPrefs.update(context) {
                                it.copy(
                                    showMoodChips = d.showMoodChips,
                                    showRecentHistory = d.showRecentHistory,
                                    enableExternalSourceSearch = d.enableExternalSourceSearch,
                                )
                            }
                        },
                    ) {
                        ToggleRow(
                            title = "Show mood chips on Music Home",
                            subtitle = "Display quick-filter pills below the Music top bar",
                            checked = prefs.showMoodChips,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(showMoodChips = v) } },
                        )
                        SettingsDivider()
                        ToggleRow(
                            title = "Show recently played history",
                            subtitle = "Include your recent tracks shelf in the Library tab",
                            checked = prefs.showRecentHistory,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(showRecentHistory = v) } },
                        )
                        SettingsDivider()
                        ToggleRow(
                            title = "Search external music sources",
                            subtitle = "Show plugin & remote source search inside Music Search",
                            checked = prefs.enableExternalSourceSearch,
                            onCheckedChange = { v -> BitChordMusicPrefs.update(context) { it.copy(enableExternalSourceSearch = v) } },
                        )
                    }
                }
            }

            if (q.isNotEmpty() && !showPerfSection && !showLyricsSection && !showPlayerSection && !showAudioSection && !showDiscoverySection) {
                item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                        Text("No settings match \"$searchQuery\"", color = LabelSecondary, fontSize = 14.sp)
                    }
                }
            }

            if (q.isEmpty()) {
                item {
                    SettingsSection(title = "DEFAULTS") {
                        ActionRow(
                            icon = Icons.Rounded.RestartAlt,
                            title = "Reset all Music & Lyrics settings",
                            subtitle = "Restores defaults without touching Flow or your library",
                            onClick = { showResetConfirm = true },
                        )
                    }
                }
                item {
                    Text(
                        text = "Yoink Music preferences are stored separately from Flow Tube. Visual layout refinements inspired by your Mochy/Rotty reference will be applied once the screenshot is shared.",
                        color = LabelSecondary.copy(alpha = 0.72f),
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }

    if (showPerformanceDialog) {
        Dialog(
            onDismissRequest = { showPerformanceDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            PerformanceScreen(onBack = { showPerformanceDialog = false })
        }
    }

    if (showLockScreenDialog) {
        Dialog(
            onDismissRequest = { showLockScreenDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            LockScreenSettingsScreen(onBack = { showLockScreenDialog = false })
        }
    }

    if (showSleepTimerDialog) {
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            title = { Text("Sleep Timer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60).forEach { mins ->
                        SleepOptionRow("$mins minutes") {
                            SleepTimerManager.start(mins)
                            showSleepTimerDialog = false
                        }
                    }
                    SleepOptionRow("End of current track") {
                        SleepTimerManager.startEndOfMedia()
                        showSleepTimerDialog = false
                    }
                    if (SleepTimerManager.isActive) {
                        SleepOptionRow("Turn off timer", accent = Color(0xFFF38BA8)) {
                            SleepTimerManager.cancel()
                            showSleepTimerDialog = false
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepTimerDialog = false }) { Text("Close") }
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset Music & Lyrics settings?") },
            text = { Text("This restores all Yoink Music and Lyrics preferences to their defaults. Your playlists, downloads, and Flow Tube settings will not be changed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        BitChordMusicPrefs.resetToDefaults(context)
                        showResetConfirm = false
                    },
                ) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SleepOptionRow(
    label: String,
    accent: Color = LabelPrimary,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(label, color = accent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SettingsSection(
    title: String,
    onReset: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = LabelSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
            )
            if (onReset != null) {
                Text(
                    text = "Reset",
                    color = BitChordTokens.YoinkLavender,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onReset)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardBg)
                    .border(0.75.dp, CardBorder, RoundedCornerShape(16.dp)),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = DividerColor,
        thickness = 0.75.dp,
        modifier = Modifier.padding(start = 16.dp),
    )
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (enabled) LabelPrimary else LabelPrimary.copy(alpha = 0.45f),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = if (enabled) LabelSecondary else LabelSecondary.copy(alpha = 0.42f),
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF121218),
                    checkedTrackColor = BitChordTokens.YoinkLavender,
                    uncheckedThumbColor = LabelPrimary.copy(alpha = 0.85f),
                    uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                    uncheckedBorderColor = Color.Transparent,
                ),
        )
    }
}

@Composable
private fun SliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = LabelPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = valueLabel,
                color = BitChordTokens.YoinkLavender,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors =
                SliderDefaults.colors(
                    thumbColor = BitChordTokens.YoinkLavender,
                    activeTrackColor = BitChordTokens.YoinkLavender,
                    inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                ),
        )
    }
}

@Composable
private fun ActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BitChordTokens.YoinkLavender.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = BitChordTokens.YoinkLavender,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = LabelPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = LabelSecondary,
                fontSize = 12.sp,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = LabelSecondary.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp),
        )
    }
}
