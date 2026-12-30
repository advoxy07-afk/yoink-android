/*
 * Independent BitChord music & lyrics preferences for Yoink.
 * Stored in its own SharedPreferences ("yoink_bitchord_music_prefs") so Flow
 * video preferences and Room schemas remain completely untouched.
 *
 * Adapted from BitChord AppSettings concepts (GPL-3.0).
 */
package com.music.bitchord.ui.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BitChordMusicSettings(
    // Lyrics
    val lyricsAutoScroll: Boolean = true,
    val lyricsWordByWord: Boolean = true,
    val lyricsSmoothSweep: Boolean = true,
    val lyricsBlurInactive: Boolean = true,
    val lyricsFontScale: Float = DEFAULT_LYRICS_FONT_SCALE,
    val lyricsShowPreviewStrip: Boolean = true,
    val lyricsDefaultTranslation: Boolean = false,
    val lyricsDefaultRomanization: Boolean = false,
    val keepScreenOnLyrics: Boolean = true,
    // Now Playing
    val backdropDimAlpha: Float = DEFAULT_BACKDROP_DIM,
    val lyricsBackdropDimAlpha: Float = DEFAULT_LYRICS_BACKDROP_DIM,
    val reduceDynamicBlur: Boolean = false,
    val showAudioFidelityBadge: Boolean = true,
    val showVolumeSlider: Boolean = true,
    val keepScreenOnPlayer: Boolean = false,
    // Discovery & Library
    val showMoodChips: Boolean = true,
    val showRecentHistory: Boolean = true,
    val enableExternalSourceSearch: Boolean = true,
) {
    companion object {
        const val MIN_LYRICS_FONT_SCALE = 0.85f
        const val MAX_LYRICS_FONT_SCALE = 1.40f
        const val DEFAULT_LYRICS_FONT_SCALE = 1.00f

        const val MIN_BACKDROP_DIM = 0.10f
        const val MAX_BACKDROP_DIM = 0.60f
        const val DEFAULT_BACKDROP_DIM = 0.22f

        const val MIN_LYRICS_BACKDROP_DIM = 0.15f
        const val MAX_LYRICS_BACKDROP_DIM = 0.65f
        const val DEFAULT_LYRICS_BACKDROP_DIM = 0.34f

        fun clampFontScale(value: Float): Float =
            if (value.isNaN()) DEFAULT_LYRICS_FONT_SCALE
            else value.coerceIn(MIN_LYRICS_FONT_SCALE, MAX_LYRICS_FONT_SCALE)

        fun clampBackdropDim(value: Float): Float =
            if (value.isNaN()) DEFAULT_BACKDROP_DIM
            else value.coerceIn(MIN_BACKDROP_DIM, MAX_BACKDROP_DIM)

        fun clampLyricsBackdropDim(value: Float): Float =
            if (value.isNaN()) DEFAULT_LYRICS_BACKDROP_DIM
            else value.coerceIn(MIN_LYRICS_BACKDROP_DIM, MAX_LYRICS_BACKDROP_DIM)
    }
}

object BitChordMusicPrefs {
    private const val PREFS_NAME = "yoink_bitchord_music_prefs"

    private const val KEY_LYRICS_AUTO_SCROLL = "lyrics_auto_scroll"
    private const val KEY_LYRICS_WORD_BY_WORD = "lyrics_word_by_word"
    private const val KEY_LYRICS_SMOOTH_SWEEP = "lyrics_smooth_sweep"
    private const val KEY_LYRICS_BLUR_INACTIVE = "lyrics_blur_inactive"
    private const val KEY_LYRICS_FONT_SCALE = "lyrics_font_scale"
    private const val KEY_LYRICS_SHOW_PREVIEW = "lyrics_show_preview_strip"
    private const val KEY_LYRICS_DEFAULT_TRANSLATION = "lyrics_default_translation"
    private const val KEY_LYRICS_DEFAULT_ROMANIZATION = "lyrics_default_romanization"
    private const val KEY_KEEP_SCREEN_ON_LYRICS = "keep_screen_on_lyrics"

    private const val KEY_BACKDROP_DIM = "backdrop_dim_alpha"
    private const val KEY_LYRICS_BACKDROP_DIM = "lyrics_backdrop_dim_alpha"
    private const val KEY_REDUCE_DYNAMIC_BLUR = "reduce_dynamic_blur"
    private const val KEY_SHOW_FIDELITY_BADGE = "show_audio_fidelity_badge"
    private const val KEY_SHOW_VOLUME_SLIDER = "show_volume_slider"
    private const val KEY_KEEP_SCREEN_ON_PLAYER = "keep_screen_on_player"

    private const val KEY_SHOW_MOOD_CHIPS = "show_mood_chips"
    private const val KEY_SHOW_RECENT_HISTORY = "show_recent_history"
    private const val KEY_ENABLE_EXTERNAL_SEARCH = "enable_external_source_search"

    private val _settings = MutableStateFlow(BitChordMusicSettings())
    val settings: StateFlow<BitChordMusicSettings> = _settings.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val d = BitChordMusicSettings()
            _settings.value =
                BitChordMusicSettings(
                    lyricsAutoScroll = sp.getBoolean(KEY_LYRICS_AUTO_SCROLL, d.lyricsAutoScroll),
                    lyricsWordByWord = sp.getBoolean(KEY_LYRICS_WORD_BY_WORD, d.lyricsWordByWord),
                    lyricsSmoothSweep = sp.getBoolean(KEY_LYRICS_SMOOTH_SWEEP, d.lyricsSmoothSweep),
                    lyricsBlurInactive = sp.getBoolean(KEY_LYRICS_BLUR_INACTIVE, d.lyricsBlurInactive),
                    lyricsFontScale = BitChordMusicSettings.clampFontScale(sp.getFloat(KEY_LYRICS_FONT_SCALE, d.lyricsFontScale)),
                    lyricsShowPreviewStrip = sp.getBoolean(KEY_LYRICS_SHOW_PREVIEW, d.lyricsShowPreviewStrip),
                    lyricsDefaultTranslation = sp.getBoolean(KEY_LYRICS_DEFAULT_TRANSLATION, d.lyricsDefaultTranslation),
                    lyricsDefaultRomanization = sp.getBoolean(KEY_LYRICS_DEFAULT_ROMANIZATION, d.lyricsDefaultRomanization),
                    keepScreenOnLyrics = sp.getBoolean(KEY_KEEP_SCREEN_ON_LYRICS, d.keepScreenOnLyrics),
                    backdropDimAlpha = BitChordMusicSettings.clampBackdropDim(sp.getFloat(KEY_BACKDROP_DIM, d.backdropDimAlpha)),
                    lyricsBackdropDimAlpha = BitChordMusicSettings.clampLyricsBackdropDim(sp.getFloat(KEY_LYRICS_BACKDROP_DIM, d.lyricsBackdropDimAlpha)),
                    reduceDynamicBlur = sp.getBoolean(KEY_REDUCE_DYNAMIC_BLUR, d.reduceDynamicBlur),
                    showAudioFidelityBadge = sp.getBoolean(KEY_SHOW_FIDELITY_BADGE, d.showAudioFidelityBadge),
                    showVolumeSlider = sp.getBoolean(KEY_SHOW_VOLUME_SLIDER, d.showVolumeSlider),
                    keepScreenOnPlayer = sp.getBoolean(KEY_KEEP_SCREEN_ON_PLAYER, d.keepScreenOnPlayer),
                    showMoodChips = sp.getBoolean(KEY_SHOW_MOOD_CHIPS, d.showMoodChips),
                    showRecentHistory = sp.getBoolean(KEY_SHOW_RECENT_HISTORY, d.showRecentHistory),
                    enableExternalSourceSearch = sp.getBoolean(KEY_ENABLE_EXTERNAL_SEARCH, d.enableExternalSourceSearch),
                )
            loaded = true
        }
    }

    fun update(
        context: Context,
        transform: (BitChordMusicSettings) -> BitChordMusicSettings,
    ) {
        ensureLoaded(context)
        val raw = transform(_settings.value)
        val sanitized =
            raw.copy(
                lyricsFontScale = BitChordMusicSettings.clampFontScale(raw.lyricsFontScale),
                backdropDimAlpha = BitChordMusicSettings.clampBackdropDim(raw.backdropDimAlpha),
                lyricsBackdropDimAlpha = BitChordMusicSettings.clampLyricsBackdropDim(raw.lyricsBackdropDimAlpha),
            )
        _settings.value = sanitized
        persist(context, sanitized)
    }

    fun resetToDefaults(context: Context) {
        val defaults = BitChordMusicSettings()
        _settings.value = defaults
        persist(context, defaults)
        loaded = true
    }

    private fun persist(
        context: Context,
        s: BitChordMusicSettings,
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LYRICS_AUTO_SCROLL, s.lyricsAutoScroll)
            .putBoolean(KEY_LYRICS_WORD_BY_WORD, s.lyricsWordByWord)
            .putBoolean(KEY_LYRICS_SMOOTH_SWEEP, s.lyricsSmoothSweep)
            .putBoolean(KEY_LYRICS_BLUR_INACTIVE, s.lyricsBlurInactive)
            .putFloat(KEY_LYRICS_FONT_SCALE, s.lyricsFontScale)
            .putBoolean(KEY_LYRICS_SHOW_PREVIEW, s.lyricsShowPreviewStrip)
            .putBoolean(KEY_LYRICS_DEFAULT_TRANSLATION, s.lyricsDefaultTranslation)
            .putBoolean(KEY_LYRICS_DEFAULT_ROMANIZATION, s.lyricsDefaultRomanization)
            .putBoolean(KEY_KEEP_SCREEN_ON_LYRICS, s.keepScreenOnLyrics)
            .putFloat(KEY_BACKDROP_DIM, s.backdropDimAlpha)
            .putFloat(KEY_LYRICS_BACKDROP_DIM, s.lyricsBackdropDimAlpha)
            .putBoolean(KEY_REDUCE_DYNAMIC_BLUR, s.reduceDynamicBlur)
            .putBoolean(KEY_SHOW_FIDELITY_BADGE, s.showAudioFidelityBadge)
            .putBoolean(KEY_SHOW_VOLUME_SLIDER, s.showVolumeSlider)
            .putBoolean(KEY_KEEP_SCREEN_ON_PLAYER, s.keepScreenOnPlayer)
            .putBoolean(KEY_SHOW_MOOD_CHIPS, s.showMoodChips)
            .putBoolean(KEY_SHOW_RECENT_HISTORY, s.showRecentHistory)
            .putBoolean(KEY_ENABLE_EXTERNAL_SEARCH, s.enableExternalSourceSearch)
            .apply()
    }
}
