package com.yoink.downloader.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yoink.downloader.BuildConfig
import com.yoink.downloader.core.AudioFormat
import com.yoink.downloader.core.Formatters
import com.yoink.downloader.core.VideoContainer
import com.yoink.downloader.data.db.CommandTemplateEntity
import com.yoink.downloader.data.db.ProfileEntity
import com.yoink.downloader.data.settings.YoinkSettings
import com.yoink.downloader.data.settings.YoinkSettingsStore
import com.yoink.downloader.designsystem.ThemeMode
import com.yoink.downloader.designsystem.YoinkBadge
import com.yoink.downloader.designsystem.YoinkColors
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
    profiles: List<ProfileEntity>,
    templates: List<CommandTemplateEntity>,
    onUpdateEngine: () -> Unit,
    onCleanupTemp: () -> Unit,
    statusMessage: String?,
) {
    val context = LocalContext.current
    val freeBytes = remember(settings.customOutputDir) {
        StorageHelper.getAvailableBytes(settings.customOutputDir)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        // Engine Health Monitor
        item {
            YoinkSectionHeader("Engine health monitor")
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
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
                        YoinkBadge(
                            text = if (engineHealth.ytDlpReady) engineHealth.ytDlpVersion else "Unavailable",
                            containerColor = if (engineHealth.ytDlpReady) YoinkColors.Success.copy(0.16f) else YoinkColors.Danger.copy(0.16f),
                            contentColor = if (engineHealth.ytDlpReady) YoinkColors.Success else YoinkColors.Danger,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        YoinkBadge(
                            text = if (engineHealth.ffmpegReady) "FFmpeg ready" else "FFmpeg missing",
                            containerColor = if (engineHealth.ffmpegReady) YoinkColors.Success.copy(0.14f) else YoinkColors.Warning.copy(0.14f),
                            contentColor = if (engineHealth.ffmpegReady) YoinkColors.Success else YoinkColors.Warning,
                        )
                        YoinkBadge(
                            text = if (engineHealth.aria2cReady) "aria2c ready" else "aria2c optional",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.Storage, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "Storage free: ${Formatters.formatBytes(freeBytes)} · Saves to Downloads/YOINK",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // General
        item {
            YoinkSectionHeader("General")
            Spacer(Modifier.height(8.dp))
            SettingsCard {
                Text("Theme", style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { scope.launch { settingsStore.setThemeMode(mode) } },
                            label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
                SettingsToggle("Dynamic color (Android 12+)", settings.dynamicColor) {
                    scope.launch { settingsStore.setDynamicColor(it) }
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
                        )
                    }
                }
                Text("Default audio format", style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioFormat.entries.forEach { a ->
                        FilterChip(
                            selected = settings.defaultAudioFormat == a,
                            onClick = { scope.launch { settingsStore.setAudioFormat(a) } },
                            label = { Text(a.ext.uppercase()) },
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
            }
        }

        // Network & Advanced
        item {
            YoinkSectionHeader("Network & advanced")
            Spacer(Modifier.height(8.dp))
            SettingsCard {
                SettingsToggle("Wi-Fi only downloads", settings.wifiOnly) {
                    scope.launch { settingsStore.setWifiOnly(it) }
                }
                SettingsToggle("Use aria2c accelerator", settings.useAria2c) {
                    scope.launch { settingsStore.setUseAria2c(it) }
                }
                SettingsToggle("Use yt-dlp nightly updates", settings.useNightlyChannel) {
                    scope.launch { settingsStore.setUseNightly(it) }
                }
                Text(
                    text = "Filename template: ${settings.filenameTemplate}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Saved Profiles & Safe Command Templates summary
        item {
            YoinkSectionHeader("Built-in profiles (${profiles.size}) & templates (${templates.size})")
            Spacer(Modifier.height(8.dp))
            SettingsCard {
                profiles.forEach { p ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(p.name, style = MaterialTheme.typography.bodyMedium)
                        YoinkBadge("${p.container.uppercase()}${p.maxHeight?.let { " ${it}p" } ?: ""}")
                    }
                }
                Spacer(Modifier.height(4.dp))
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
                    text = "SEE IT. YOINK IT. Free, ad-free, open-source Android media downloader licensed under GPL-3.0.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Powered by yt-dlp, FFmpeg, aria2c, and youtubedl-android. Inspired by the architecture of Seal (JunkFood02/Seal, GPL-3.0).",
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
