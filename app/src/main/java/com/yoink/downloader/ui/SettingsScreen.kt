package com.yoink.downloader.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yoink.downloader.BuildConfig
import com.yoink.downloader.core.AudioFormat
import com.yoink.downloader.core.DownloadStatus
import com.yoink.downloader.core.Formatters
import com.yoink.downloader.core.VideoContainer
import com.yoink.downloader.data.db.CommandTemplateEntity
import com.yoink.downloader.data.db.DownloadEntity
import com.yoink.downloader.data.db.ProfileEntity
import com.yoink.downloader.data.settings.YoinkSettings
import com.yoink.downloader.data.settings.YoinkSettingsStore
import com.yoink.downloader.designsystem.AccentPreset
import com.yoink.downloader.designsystem.ThemeMode
import com.yoink.downloader.designsystem.YoinkColors
import com.yoink.downloader.designsystem.YoinkPill
import com.yoink.downloader.designsystem.YoinkSectionHeader
import com.yoink.downloader.downloader.EngineHealth
import com.yoink.downloader.storage.StorageHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: YoinkSettings,
    settingsStore: YoinkSettingsStore,
    scope: CoroutineScope,
    engineHealth: EngineHealth,
    downloads: List<DownloadEntity>,
    profiles: List<ProfileEntity>,
    templates: List<CommandTemplateEntity>,
    onUpdateEngine: () -> Unit,
    onCleanupTemp: () -> Unit,
    onPlaybackSpeedChanged: (Float) -> Unit,
    statusMessage: String?,
    bottomContentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val context = LocalContext.current
    val freeBytes = remember(settings.customOutputDir) {
        StorageHelper.getAvailableBytes(settings.customOutputDir)
    }
    val downloadedBytes = remember(downloads) {
        downloads.filter { it.parsedStatus == DownloadStatus.COMPLETED }
            .sumOf { it.fileSizeBytes ?: 0L }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 16.dp,
            bottom = 28.dp + bottomContentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        // Playback
        item {
            YoinkSectionHeader("Playback")
            Spacer(Modifier.height(8.dp))
            SettingsCard {
                Text(
                    text = "Default speed: ${String.format("%.2fx", settings.defaultPlaybackSpeed)}",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                        FilterChip(
                            selected = kotlin.math.abs(settings.defaultPlaybackSpeed - speed) < 0.05f,
                            onClick = {
                                scope.launch { settingsStore.setPlaybackSpeed(speed) }
                                onPlaybackSpeedChanged(speed)
                            },
                            label = { Text("${speed}x") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
                SettingsToggle("Resume from last position", settings.resumePlayback) {
                    scope.launch { settingsStore.setResumePlayback(it) }
                }
                SettingsToggle("Background playback", settings.backgroundPlayback) {
                    scope.launch { settingsStore.setBackgroundPlayback(it) }
                }
                SettingsToggle("Open Now Playing in lyrics mode", settings.defaultLyricsMode) {
                    scope.launch { settingsStore.setDefaultLyricsMode(it) }
                }
            }
        }

        // Lyrics
        item {
            YoinkSectionHeader("Lyrics")
            Spacer(Modifier.height(8.dp))
            SettingsCard {
                SettingsToggle("Enable synchronized lyrics", settings.lyricsEnabled) {
                    scope.launch { settingsStore.setLyricsEnabled(it) }
                }
                SettingsToggle("Auto-search LRCLIB for offline tracks", settings.autoLyricsSearch) {
                    scope.launch { settingsStore.setAutoLyricsSearch(it) }
                }
                SettingsToggle("Auto-scroll active line", settings.lyricsAutoScroll) {
                    scope.launch { settingsStore.setLyricsAutoScroll(it) }
                }
                Column {
                    Text(
                        text = "Font size: ${settings.lyricsFontSizeSp.toInt()}sp",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Slider(
                        value = settings.lyricsFontSizeSp,
                        onValueChange = { scope.launch { settingsStore.setLyricsFontSize(it) } },
                        valueRange = 16f..34f,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Global sync offset",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { scope.launch { settingsStore.setLyricsOffsetMs(settings.lyricsOffsetMs - 500L) } },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "-0.5s", modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = String.format("%+.1fs", settings.lyricsOffsetMs / 1000f),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        IconButton(
                            onClick = { scope.launch { settingsStore.setLyricsOffsetMs(settings.lyricsOffsetMs + 500L) } },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "+0.5s", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Appearance
        item {
            YoinkSectionHeader("Appearance")
            Spacer(Modifier.height(8.dp))
            SettingsCard {
                Text("Theme", style = MaterialTheme.typography.bodyLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { scope.launch { settingsStore.setThemeMode(mode) } },
                            label = {
                                Text(
                                    when (mode) {
                                        ThemeMode.AMOLED -> "AMOLED"
                                        else -> mode.name.lowercase().replaceFirstChar { it.uppercase() }
                                    }
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
                Text("Accent", style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccentPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.accentPreset == preset,
                            onClick = { scope.launch { settingsStore.setAccentPreset(preset) } },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(preset.darkColor),
                                )
                            },
                            label = { Text(preset.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
                Text("Player skin", style = MaterialTheme.typography.bodyLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    com.yoink.downloader.data.settings.PlayerSkin.entries.forEach { skin ->
                        FilterChip(
                            selected = settings.playerSkin == skin,
                            onClick = { scope.launch { settingsStore.setPlayerSkin(skin) } },
                            label = { Text(skin.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
                SettingsToggle("Artwork-derived player background", settings.artworkBackgroundEffects) {
                    scope.launch { settingsStore.setArtworkBackground(it) }
                }
                SettingsToggle("Clipboard link suggestions", settings.clipboardSuggestions) {
                    scope.launch { settingsStore.setClipboardSuggestions(it) }
                }
            }
        }

        // Downloads
        item {
            YoinkSectionHeader("Downloads")
            Spacer(Modifier.height(8.dp))
            SettingsCard {
                Text("Default video container", style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoContainer.entries.forEach { c ->
                        FilterChip(
                            selected = settings.defaultVideoContainer == c,
                            onClick = { scope.launch { settingsStore.setVideoContainer(c) } },
                            label = { Text(c.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
                Text("Default audio format", style = MaterialTheme.typography.bodyLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AudioFormat.entries.forEach { a ->
                        FilterChip(
                            selected = settings.defaultAudioFormat == a,
                            onClick = { scope.launch { settingsStore.setAudioFormat(a) } },
                            label = { Text(a.ext.uppercase()) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
                Text("Concurrent downloads: ${settings.maxConcurrentDownloads}", style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3).forEach { n ->
                        FilterChip(
                            selected = settings.maxConcurrentDownloads == n,
                            onClick = { scope.launch { settingsStore.setMaxConcurrency(n) } },
                            label = { Text("$n") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
                SettingsToggle("Embed metadata & creator", settings.embedMetadata) {
                    scope.launch { settingsStore.setEmbedMetadata(it) }
                }
                SettingsToggle("Embed cover thumbnail", settings.embedThumbnail) {
                    scope.launch { settingsStore.setEmbedThumbnail(it) }
                }
                SettingsToggle("Embed subtitles when available", settings.embedSubtitles) {
                    scope.launch { settingsStore.setEmbedSubtitles(it) }
                }
                SettingsToggle("Wi-Fi only downloads", settings.wifiOnly) {
                    scope.launch { settingsStore.setWifiOnly(it) }
                }
                SettingsToggle("Use aria2c accelerator", settings.useAria2c) {
                    scope.launch { settingsStore.setUseAria2c(it) }
                }
                SettingsToggle("Use yt-dlp nightly updates", settings.useNightlyChannel) {
                    scope.launch { settingsStore.setUseNightly(it) }
                }
            }
        }

        // Streaming & Flow Features
        item {
            YoinkSectionHeader("Streaming & YouTube")
            Spacer(Modifier.height(8.dp))
            SettingsCard {
                SettingsToggle("SponsorBlock auto-skip", settings.sponsorBlockEnabled) {
                    scope.launch { settingsStore.setSponsorBlockEnabled(it) }
                }
                SettingsToggle("Autoplay radio queue", settings.autoplayEnabled) {
                    scope.launch { settingsStore.setAutoplayEnabled(it) }
                }
                SettingsToggle("Translate lyrics (when supported)", settings.lyricsTranslationEnabled) {
                    scope.launch { settingsStore.setLyricsTranslationEnabled(it) }
                }
                Text("Preferred stream quality: ${settings.preferredStreamQuality}p", style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(360, 480, 720, 1080).forEach { q ->
                        FilterChip(
                            selected = settings.preferredStreamQuality == q,
                            onClick = { scope.launch { settingsStore.setPreferredStreamQuality(q) } },
                            label = { Text("${q}p") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
            }
        }

        // Storage & Engine Health Monitor
        item {
            YoinkSectionHeader("Storage & engine")
            Spacer(Modifier.height(8.dp))
            SettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Bolt, null, tint = MaterialTheme.colorScheme.primary)
                        Text("yt-dlp", style = MaterialTheme.typography.titleMedium)
                    }
                    YoinkPill(
                        text = if (engineHealth.ytDlpReady) engineHealth.ytDlpVersion else "Unavailable",
                        containerColor = if (engineHealth.ytDlpReady) YoinkColors.Success.copy(0.16f) else YoinkColors.Danger.copy(0.16f),
                        contentColor = if (engineHealth.ytDlpReady) YoinkColors.Success else YoinkColors.Danger,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YoinkPill(
                        text = if (engineHealth.ffmpegReady) "FFmpeg ready" else "FFmpeg missing",
                        containerColor = if (engineHealth.ffmpegReady) YoinkColors.Success.copy(0.14f) else YoinkColors.Warning.copy(0.14f),
                        contentColor = if (engineHealth.ffmpegReady) YoinkColors.Success else YoinkColors.Warning,
                    )
                    YoinkPill(
                        text = if (engineHealth.aria2cReady) "aria2c ready" else "aria2c optional",
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Storage, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "Media: ${Formatters.formatBytes(downloadedBytes)} · Free: ${Formatters.formatBytes(freeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (!statusMessage.isNullOrBlank()) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onUpdateEngine,
                        enabled = !engineHealth.updating && engineHealth.ytDlpReady,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        if (engineHealth.updating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Update yt-dlp")
                    }
                    OutlinedButton(
                        onClick = onCleanupTemp,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.CleaningServices, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clean cache")
                    }
                }
            }
        }

        // Profiles & Safe Command Templates
        item {
            YoinkSectionHeader("Profiles (${profiles.size}) & templates (${templates.size})")
            Spacer(Modifier.height(8.dp))
            SettingsCard {
                profiles.forEach { p ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(p.name, style = MaterialTheme.typography.bodyMedium)
                        YoinkPill("${p.container.uppercase()}${p.maxHeight?.let { " ${it}p" } ?: ""}")
                    }
                }
                Spacer(Modifier.height(2.dp))
                templates.forEach { t ->
                    Column {
                        Text(t.name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            t.args,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // About & GPL-3.0 Attribution
        item {
            YoinkSectionHeader("About")
            Spacer(Modifier.height(8.dp))
            SettingsCard {
                Text("YOINK v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Your media. Your way. Free, ad-free, open-source Android media downloader & player licensed under GPL-3.0.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Built with AndroidX Media3 ExoPlayer, Palette, yt-dlp, FFmpeg, aria2c, and youtubedl-android. Optional lyrics via LRCLIB API. Inspired by Seal (JunkFood02/Seal, GPL-3.0).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.clickable {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/advoxy07-afk/yoink-android"))
                            )
                        }
                    },
                ) {
                    Text(
                        text = "View source on GitHub",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
