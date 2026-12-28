package com.yoink.downloader.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yoink.downloader.core.AudioFormat
import com.yoink.downloader.core.VideoContainer
import com.yoink.downloader.designsystem.AccentPreset
import com.yoink.downloader.designsystem.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.yoinkDataStore by preferencesDataStore(name = "yoink_settings")

enum class PlayerSkin(val label: String) {
    DEFAULT("Default"),
    VINYL("Vinyl"),
    POSTER("Poster"),
    TAPE_DECK("Tape Deck"),
}

data class YoinkSettings(
    // Appearance
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.LAVENDER,
    val artworkBackgroundEffects: Boolean = true,
    val playerSkin: PlayerSkin = PlayerSkin.DEFAULT,
    // General
    val clipboardSuggestions: Boolean = true,
    val hapticsEnabled: Boolean = true,
    // Downloads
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
    // Playback
    val defaultPlaybackSpeed: Float = 1.0f,
    val resumePlayback: Boolean = true,
    val backgroundPlayback: Boolean = true,
    val defaultLyricsMode: Boolean = false,
    // Lyrics
    val lyricsEnabled: Boolean = true,
    val autoLyricsSearch: Boolean = true,
    val lyricsFontSizeSp: Float = 24f,
    val lyricsAutoScroll: Boolean = true,
    val lyricsOffsetMs: Long = 0L,
    val lyricsTranslationEnabled: Boolean = false,
    // Flow / YouTube & Playback Enhancements
    val sponsorBlockEnabled: Boolean = true,
    val autoplayEnabled: Boolean = true,
    val preferredStreamQuality: Int = 720,
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: String = "Flat",
    val equalizerBands: String = "0,0,0,0,0",
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
    val loudnessGainMb: Int = 0,
)

class YoinkSettingsStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val ARTWORK_BG = booleanPreferencesKey("artwork_bg")
        val PLAYER_SKIN = stringPreferencesKey("player_skin")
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

        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val RESUME_PLAYBACK = booleanPreferencesKey("resume_playback")
        val BACKGROUND_PLAYBACK = booleanPreferencesKey("background_playback")
        val DEFAULT_LYRICS_MODE = booleanPreferencesKey("default_lyrics_mode")

        val LYRICS_ENABLED = booleanPreferencesKey("lyrics_enabled")
        val AUTO_LYRICS_SEARCH = booleanPreferencesKey("auto_lyrics_search")
        val LYRICS_FONT_SIZE = floatPreferencesKey("lyrics_font_size")
        val LYRICS_AUTO_SCROLL = booleanPreferencesKey("lyrics_auto_scroll")
        val LYRICS_OFFSET_MS = longPreferencesKey("lyrics_offset_ms")
        val LYRICS_TRANSLATION = booleanPreferencesKey("lyrics_translation")

        val SPONSORBLOCK_ENABLED = booleanPreferencesKey("sponsorblock_enabled")
        val AUTOPLAY_ENABLED = booleanPreferencesKey("autoplay_enabled")
        val STREAM_QUALITY = intPreferencesKey("stream_quality")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val BASS_BOOST = intPreferencesKey("bass_boost")
        val VIRTUALIZER = intPreferencesKey("virtualizer")
        val LOUDNESS_GAIN = intPreferencesKey("loudness_gain")
    }

    val settingsFlow: Flow<YoinkSettings> = context.yoinkDataStore.data.map { p ->
        YoinkSettings(
            themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME_MODE] ?: ThemeMode.DARK.name) }.getOrDefault(ThemeMode.DARK),
            accentPreset = runCatching { AccentPreset.valueOf(p[Keys.ACCENT_PRESET] ?: AccentPreset.LAVENDER.name) }.getOrDefault(AccentPreset.LAVENDER),
            artworkBackgroundEffects = p[Keys.ARTWORK_BG] ?: true,
            playerSkin = runCatching { PlayerSkin.valueOf(p[Keys.PLAYER_SKIN] ?: PlayerSkin.DEFAULT.name) }.getOrDefault(PlayerSkin.DEFAULT),
            clipboardSuggestions = p[Keys.CLIPBOARD_SUGGESTIONS] ?: true,
            hapticsEnabled = p[Keys.HAPTICS] ?: true,
            defaultVideoContainer = runCatching { VideoContainer.valueOf(p[Keys.VIDEO_CONTAINER] ?: VideoContainer.MP4.name) }.getOrDefault(VideoContainer.MP4),
            defaultAudioFormat = runCatching { AudioFormat.valueOf(p[Keys.AUDIO_FORMAT] ?: AudioFormat.M4A.name) }.getOrDefault(AudioFormat.M4A),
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
            defaultPlaybackSpeed = (p[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
            resumePlayback = p[Keys.RESUME_PLAYBACK] ?: true,
            backgroundPlayback = p[Keys.BACKGROUND_PLAYBACK] ?: true,
            defaultLyricsMode = p[Keys.DEFAULT_LYRICS_MODE] ?: false,
            lyricsEnabled = p[Keys.LYRICS_ENABLED] ?: true,
            autoLyricsSearch = p[Keys.AUTO_LYRICS_SEARCH] ?: true,
            lyricsFontSizeSp = (p[Keys.LYRICS_FONT_SIZE] ?: 24f).coerceIn(16f, 34f),
            lyricsAutoScroll = p[Keys.LYRICS_AUTO_SCROLL] ?: true,
            lyricsOffsetMs = p[Keys.LYRICS_OFFSET_MS] ?: 0L,
            lyricsTranslationEnabled = p[Keys.LYRICS_TRANSLATION] ?: false,
            sponsorBlockEnabled = p[Keys.SPONSORBLOCK_ENABLED] ?: true,
            autoplayEnabled = p[Keys.AUTOPLAY_ENABLED] ?: true,
            preferredStreamQuality = p[Keys.STREAM_QUALITY] ?: 720,
            equalizerEnabled = p[Keys.EQ_ENABLED] ?: false,
            equalizerPreset = p[Keys.EQ_PRESET] ?: "Flat",
            equalizerBands = p[Keys.EQ_BANDS] ?: "0,0,0,0,0",
            bassBoostStrength = (p[Keys.BASS_BOOST] ?: 0).coerceIn(0, 1000),
            virtualizerStrength = (p[Keys.VIRTUALIZER] ?: 0).coerceIn(0, 1000),
            loudnessGainMb = (p[Keys.LOUDNESS_GAIN] ?: 0).coerceIn(0, 1200),
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = update { it[Keys.THEME_MODE] = mode.name }
    suspend fun setAccentPreset(accent: AccentPreset) = update { it[Keys.ACCENT_PRESET] = accent.name }
    suspend fun setArtworkBackground(enabled: Boolean) = update { it[Keys.ARTWORK_BG] = enabled }
    suspend fun setPlayerSkin(skin: PlayerSkin) = update { it[Keys.PLAYER_SKIN] = skin.name }
    suspend fun setClipboardSuggestions(enabled: Boolean) = update { it[Keys.CLIPBOARD_SUGGESTIONS] = enabled }
    suspend fun setVideoContainer(c: VideoContainer) = update { it[Keys.VIDEO_CONTAINER] = c.name }
    suspend fun setAudioFormat(a: AudioFormat) = update { it[Keys.AUDIO_FORMAT] = a.name }
    suspend fun setMaxConcurrency(n: Int) = update { it[Keys.MAX_CONCURRENCY] = n.coerceIn(1, 3) }
    suspend fun setEmbedMetadata(enabled: Boolean) = update { it[Keys.EMBED_METADATA] = enabled }
    suspend fun setEmbedThumbnail(enabled: Boolean) = update { it[Keys.EMBED_THUMBNAIL] = enabled }
    suspend fun setEmbedSubtitles(enabled: Boolean) = update { it[Keys.EMBED_SUBTITLES] = enabled }
    suspend fun setWifiOnly(enabled: Boolean) = update { it[Keys.WIFI_ONLY] = enabled }
    suspend fun setUseAria2c(enabled: Boolean) = update { it[Keys.USE_ARIA2C] = enabled }
    suspend fun setUseNightly(enabled: Boolean) = update { it[Keys.USE_NIGHTLY] = enabled }
    suspend fun setPlaybackSpeed(speed: Float) = update { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    suspend fun setResumePlayback(enabled: Boolean) = update { it[Keys.RESUME_PLAYBACK] = enabled }
    suspend fun setBackgroundPlayback(enabled: Boolean) = update { it[Keys.BACKGROUND_PLAYBACK] = enabled }
    suspend fun setDefaultLyricsMode(enabled: Boolean) = update { it[Keys.DEFAULT_LYRICS_MODE] = enabled }
    suspend fun setLyricsEnabled(enabled: Boolean) = update { it[Keys.LYRICS_ENABLED] = enabled }
    suspend fun setAutoLyricsSearch(enabled: Boolean) = update { it[Keys.AUTO_LYRICS_SEARCH] = enabled }
    suspend fun setLyricsFontSize(sp: Float) = update { it[Keys.LYRICS_FONT_SIZE] = sp.coerceIn(16f, 34f) }
    suspend fun setLyricsAutoScroll(enabled: Boolean) = update { it[Keys.LYRICS_AUTO_SCROLL] = enabled }
    suspend fun setLyricsOffsetMs(offset: Long) = update { it[Keys.LYRICS_OFFSET_MS] = offset }
    suspend fun setLyricsTranslationEnabled(enabled: Boolean) = update { it[Keys.LYRICS_TRANSLATION] = enabled }
    suspend fun setSponsorBlockEnabled(enabled: Boolean) = update { it[Keys.SPONSORBLOCK_ENABLED] = enabled }
    suspend fun setAutoplayEnabled(enabled: Boolean) = update { it[Keys.AUTOPLAY_ENABLED] = enabled }
    suspend fun setPreferredStreamQuality(height: Int) = update { it[Keys.STREAM_QUALITY] = height }
    suspend fun setEqualizerState(
        enabled: Boolean,
        preset: String,
        bands: String,
        bassBoost: Int,
        virtualizer: Int,
        loudnessGainMb: Int,
    ) = update {
        it[Keys.EQ_ENABLED] = enabled
        it[Keys.EQ_PRESET] = preset
        it[Keys.EQ_BANDS] = bands
        it[Keys.BASS_BOOST] = bassBoost.coerceIn(0, 1000)
        it[Keys.VIRTUALIZER] = virtualizer.coerceIn(0, 1000)
        it[Keys.LOUDNESS_GAIN] = loudnessGainMb.coerceIn(0, 1200)
    }
    suspend fun recordEngineVersion(version: String) = update {
        it[Keys.YTDLP_VERSION] = version
        it[Keys.LAST_UPDATE_CHECK] = System.currentTimeMillis()
    }

    private suspend fun update(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.yoinkDataStore.edit(block)
    }
}
