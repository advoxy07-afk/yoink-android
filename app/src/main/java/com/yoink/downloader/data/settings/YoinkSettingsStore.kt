package com.yoink.downloader.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yoink.downloader.core.AudioFormat
import com.yoink.downloader.core.VideoContainer
import com.yoink.downloader.designsystem.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.yoinkDataStore by preferencesDataStore(name = "yoink_settings")

data class YoinkSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val clipboardSuggestions: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val defaultVideoContainer: VideoContainer = VideoContainer.MP4,
    val defaultAudioFormat: AudioFormat = AudioFormat.M4A,
    val maxConcurrentDownloads: Int = 2,
    val embedMetadata: Boolean = true,
    val embedThumbnail: Boolean = true,
    val embedSubtitles: Boolean = false,
    val subtitleLanguage: String = "en",
    val autoCaptions: Boolean = false,
    val filenameTemplate: String = "%(title).180B.%(ext)s",
    val customOutputDir: String = "",
    val wifiOnly: Boolean = false,
    val autoRetryCount: Int = 1,
    val useAria2c: Boolean = false,
    val useNightlyChannel: Boolean = true,
    val lastEngineUpdateCheckMs: Long = 0L,
    val cachedYtDlpVersion: String = "",
    val advancedMode: Boolean = false,
)

class YoinkSettingsStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val CLIPBOARD_SUGGESTIONS = booleanPreferencesKey("clipboard_suggestions")
        val HAPTICS = booleanPreferencesKey("haptics")
        val VIDEO_CONTAINER = stringPreferencesKey("video_container")
        val AUDIO_FORMAT = stringPreferencesKey("audio_format")
        val MAX_CONCURRENCY = intPreferencesKey("max_concurrency")
        val EMBED_METADATA = booleanPreferencesKey("embed_metadata")
        val EMBED_THUMBNAIL = booleanPreferencesKey("embed_thumbnail")
        val EMBED_SUBTITLES = booleanPreferencesKey("embed_subtitles")
        val SUBTITLE_LANG = stringPreferencesKey("subtitle_lang")
        val AUTO_CAPTIONS = booleanPreferencesKey("auto_captions")
        val FILENAME_TEMPLATE = stringPreferencesKey("filename_template")
        val OUTPUT_DIR = stringPreferencesKey("output_dir")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val AUTO_RETRY = intPreferencesKey("auto_retry")
        val USE_ARIA2C = booleanPreferencesKey("use_aria2c")
        val USE_NIGHTLY = booleanPreferencesKey("use_nightly")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
        val YTDLP_VERSION = stringPreferencesKey("ytdlp_version")
        val ADVANCED_MODE = booleanPreferencesKey("advanced_mode")
    }

    val settingsFlow: Flow<YoinkSettings> = context.yoinkDataStore.data.map { p ->
        YoinkSettings(
            themeMode = runCatching {
                ThemeMode.valueOf(p[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            dynamicColor = p[Keys.DYNAMIC_COLOR] ?: false,
            clipboardSuggestions = p[Keys.CLIPBOARD_SUGGESTIONS] ?: true,
            hapticsEnabled = p[Keys.HAPTICS] ?: true,
            defaultVideoContainer = runCatching {
                VideoContainer.valueOf(p[Keys.VIDEO_CONTAINER] ?: VideoContainer.MP4.name)
            }.getOrDefault(VideoContainer.MP4),
            defaultAudioFormat = runCatching {
                AudioFormat.valueOf(p[Keys.AUDIO_FORMAT] ?: AudioFormat.M4A.name)
            }.getOrDefault(AudioFormat.M4A),
            maxConcurrentDownloads = (p[Keys.MAX_CONCURRENCY] ?: 2).coerceIn(1, 3),
            embedMetadata = p[Keys.EMBED_METADATA] ?: true,
            embedThumbnail = p[Keys.EMBED_THUMBNAIL] ?: true,
            embedSubtitles = p[Keys.EMBED_SUBTITLES] ?: false,
            subtitleLanguage = p[Keys.SUBTITLE_LANG] ?: "en",
            autoCaptions = p[Keys.AUTO_CAPTIONS] ?: false,
            filenameTemplate = p[Keys.FILENAME_TEMPLATE] ?: "%(title).180B.%(ext)s",
            customOutputDir = p[Keys.OUTPUT_DIR] ?: "",
            wifiOnly = p[Keys.WIFI_ONLY] ?: false,
            autoRetryCount = (p[Keys.AUTO_RETRY] ?: 1).coerceIn(0, 3),
            useAria2c = p[Keys.USE_ARIA2C] ?: false,
            useNightlyChannel = p[Keys.USE_NIGHTLY] ?: true,
            lastEngineUpdateCheckMs = p[Keys.LAST_UPDATE_CHECK] ?: 0L,
            cachedYtDlpVersion = p[Keys.YTDLP_VERSION] ?: "",
            advancedMode = p[Keys.ADVANCED_MODE] ?: false,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = update { it[Keys.THEME_MODE] = mode.name }
    suspend fun setDynamicColor(enabled: Boolean) = update { it[Keys.DYNAMIC_COLOR] = enabled }
    suspend fun setClipboardSuggestions(enabled: Boolean) = update { it[Keys.CLIPBOARD_SUGGESTIONS] = enabled }
    suspend fun setHaptics(enabled: Boolean) = update { it[Keys.HAPTICS] = enabled }
    suspend fun setVideoContainer(c: VideoContainer) = update { it[Keys.VIDEO_CONTAINER] = c.name }
    suspend fun setAudioFormat(a: AudioFormat) = update { it[Keys.AUDIO_FORMAT] = a.name }
    suspend fun setMaxConcurrency(n: Int) = update { it[Keys.MAX_CONCURRENCY] = n.coerceIn(1, 3) }
    suspend fun setEmbedMetadata(enabled: Boolean) = update { it[Keys.EMBED_METADATA] = enabled }
    suspend fun setEmbedThumbnail(enabled: Boolean) = update { it[Keys.EMBED_THUMBNAIL] = enabled }
    suspend fun setEmbedSubtitles(enabled: Boolean) = update { it[Keys.EMBED_SUBTITLES] = enabled }
    suspend fun setSubtitleLanguage(lang: String) = update { it[Keys.SUBTITLE_LANG] = lang.trim().ifBlank { "en" } }
    suspend fun setAutoCaptions(enabled: Boolean) = update { it[Keys.AUTO_CAPTIONS] = enabled }
    suspend fun setFilenameTemplate(t: String) = update { it[Keys.FILENAME_TEMPLATE] = t.trim().ifBlank { "%(title).180B.%(ext)s" } }
    suspend fun setCustomOutputDir(path: String) = update { it[Keys.OUTPUT_DIR] = path.trim() }
    suspend fun setWifiOnly(enabled: Boolean) = update { it[Keys.WIFI_ONLY] = enabled }
    suspend fun setAutoRetry(n: Int) = update { it[Keys.AUTO_RETRY] = n.coerceIn(0, 3) }
    suspend fun setUseAria2c(enabled: Boolean) = update { it[Keys.USE_ARIA2C] = enabled }
    suspend fun setUseNightly(enabled: Boolean) = update { it[Keys.USE_NIGHTLY] = enabled }
    suspend fun setAdvancedMode(enabled: Boolean) = update { it[Keys.ADVANCED_MODE] = enabled }
    suspend fun recordEngineVersion(version: String) = update {
        it[Keys.YTDLP_VERSION] = version
        it[Keys.LAST_UPDATE_CHECK] = System.currentTimeMillis()
    }

    private suspend fun update(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.yoinkDataStore.edit(block)
    }
}
