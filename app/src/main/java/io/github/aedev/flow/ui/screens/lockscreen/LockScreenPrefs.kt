/*
 * Yoink Immersive Lock Screen preferences and pure display/launch logic.
 * Stored in independent SharedPreferences ("yoink_lock_screen_prefs") so
 * Flow Tube preferences and database schemas remain untouched.
 */
package io.github.aedev.flow.ui.screens.lockscreen

import android.content.Context
import io.github.aedev.flow.data.lyrics.LyricsEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class LockScreenClockStyle(val label: String) {
    LARGE("Large"),
    COMPACT("Compact"),
}

enum class LockScreenClockFont(val label: String) {
    BOLD("Bold"),
    MEDIUM("Medium"),
    LIGHT("Light"),
}

data class LockScreenSettings(
    // Primary controls (mirrors the Lock Screen settings card)
    val enabled: Boolean = false,
    val showWhilePaused: Boolean = true,
    val clockStyle: LockScreenClockStyle = LockScreenClockStyle.COMPACT,
    val animatedArtwork: Boolean = true,
    val tallArtwork: Boolean = true,
    val showQuickButtons: Boolean = true,
    val keepScreenAwake: Boolean = false,
    // Advanced customization subsection
    val artworkBlur: Boolean = true,
    val backgroundDarkness: Float = LockScreenLogic.DEFAULT_DARKNESS,
    val artworkSaturation: Float = LockScreenLogic.DEFAULT_SATURATION,
    val clockFont: LockScreenClockFont = LockScreenClockFont.BOLD,
    val accentDateTint: Boolean = true,
    val showLyrics: Boolean = true,
    val gestureControls: Boolean = true,
    val showPlaybackControls: Boolean = true,
    val showSongInfo: Boolean = true,
    val autoArtworkTransitions: Boolean = true,
    val reducedAnimations: Boolean = false,
    val ambientDisplay: Boolean = false,
)

/**
 * Pure, Android-free helpers for the Yoink Immersive Lock Screen so every rule
 * can be verified directly on the JVM.
 */
object LockScreenLogic {
    const val MIN_DARKNESS = 0.05f
    const val MAX_DARKNESS = 0.85f
    const val DEFAULT_DARKNESS = 0.34f

    const val MIN_SATURATION = 0.0f
    const val MAX_SATURATION = 1.5f
    const val DEFAULT_SATURATION = 1.0f

    const val TALL_ASPECT_RATIO = 3f / 4f
    const val SQUARE_ASPECT_RATIO = 1f

    fun clampBackgroundDarkness(value: Float): Float {
        if (!value.isFinite()) return DEFAULT_DARKNESS
        return value.coerceIn(MIN_DARKNESS, MAX_DARKNESS)
    }

    fun clampArtworkSaturation(value: Float): Float {
        if (!value.isFinite()) return DEFAULT_SATURATION
        return value.coerceIn(MIN_SATURATION, MAX_SATURATION)
    }

    fun shouldArmLauncher(
        enabled: Boolean,
        isPlaying: Boolean,
        showWhilePaused: Boolean,
        hasTrack: Boolean,
    ): Boolean = enabled && (isPlaying || (showWhilePaused && hasTrack))

    fun effectiveReducedMotion(
        userReduced: Boolean,
        batterySaverActive: Boolean,
    ): Boolean = userReduced || batterySaverActive

    fun shouldPlayAnimatedArtwork(
        settingEnabled: Boolean,
        ambientDisplay: Boolean,
        reducedMotion: Boolean,
    ): Boolean = settingEnabled && !ambientDisplay && !reducedMotion

    fun artworkAspectRatio(tallArtwork: Boolean): Float =
        if (tallArtwork) TALL_ASPECT_RATIO else SQUARE_ASPECT_RATIO

    fun activeLyricIndex(
        lines: List<LyricsEntry>,
        positionMs: Long,
        offsetMs: Long,
    ): Int {
        if (lines.isEmpty()) return -1
        val effectivePos = positionMs - offsetMs
        var lo = 0
        var hi = lines.lastIndex
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].time <= effectivePos) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    fun formatClockTime(
        hourOfDay: Int,
        minute: Int,
        is24Hour: Boolean,
        locale: Locale = Locale.getDefault(),
    ): String {
        val safeMinute = minute.coerceIn(0, 59)
        val safeHour = ((hourOfDay % 24) + 24) % 24
        return if (is24Hour) {
            String.format(locale, "%02d:%02d", safeHour, safeMinute)
        } else {
            val displayHour = when {
                safeHour == 0 -> 12
                safeHour > 12 -> safeHour - 12
                else -> safeHour
            }
            String.format(locale, "%d:%02d", displayHour, safeMinute)
        }
    }

    fun clampTransitionDurationMs(
        autoTransitions: Boolean,
        reducedMotion: Boolean,
        defaultMs: Int = 520,
    ): Int = if (!autoTransitions || reducedMotion) 0 else defaultMs.coerceAtLeast(0)
}

object LockScreenPrefs {
    private const val PREFS_NAME = "yoink_lock_screen_prefs"

    private const val KEY_ENABLED = "ls_enabled"
    private const val KEY_SHOW_WHILE_PAUSED = "ls_show_while_paused"
    private const val KEY_CLOCK_STYLE = "ls_clock_style"
    private const val KEY_ANIMATED_ARTWORK = "ls_animated_artwork"
    private const val KEY_TALL_ARTWORK = "ls_tall_artwork"
    private const val KEY_SHOW_QUICK_BUTTONS = "ls_show_quick_buttons"
    private const val KEY_KEEP_SCREEN_AWAKE = "ls_keep_screen_awake"

    private const val KEY_ARTWORK_BLUR = "ls_artwork_blur"
    private const val KEY_BACKGROUND_DARKNESS = "ls_background_darkness"
    private const val KEY_ARTWORK_SATURATION = "ls_artwork_saturation"
    private const val KEY_CLOCK_FONT = "ls_clock_font"
    private const val KEY_ACCENT_DATE_TINT = "ls_accent_date_tint"
    private const val KEY_SHOW_LYRICS = "ls_show_lyrics"
    private const val KEY_GESTURE_CONTROLS = "ls_gesture_controls"
    private const val KEY_SHOW_PLAYBACK_CONTROLS = "ls_show_playback_controls"
    private const val KEY_SHOW_SONG_INFO = "ls_show_song_info"
    private const val KEY_AUTO_TRANSITIONS = "ls_auto_artwork_transitions"
    private const val KEY_REDUCED_ANIMATIONS = "ls_reduced_animations"
    private const val KEY_AMBIENT_DISPLAY = "ls_ambient_display"

    @Volatile
    private var loaded = false

    private val _settings = MutableStateFlow(LockScreenSettings())
    val settings: StateFlow<LockScreenSettings> = _settings.asStateFlow()

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val clockStyle =
                sp.getString(KEY_CLOCK_STYLE, LockScreenClockStyle.COMPACT.name)
                    ?.let { name -> LockScreenClockStyle.entries.firstOrNull { it.name == name } }
                    ?: LockScreenClockStyle.COMPACT
            val clockFont =
                sp.getString(KEY_CLOCK_FONT, LockScreenClockFont.BOLD.name)
                    ?.let { name -> LockScreenClockFont.entries.firstOrNull { it.name == name } }
                    ?: LockScreenClockFont.BOLD
            _settings.value =
                LockScreenSettings(
                    enabled = sp.getBoolean(KEY_ENABLED, false),
                    showWhilePaused = sp.getBoolean(KEY_SHOW_WHILE_PAUSED, true),
                    clockStyle = clockStyle,
                    animatedArtwork = sp.getBoolean(KEY_ANIMATED_ARTWORK, true),
                    tallArtwork = sp.getBoolean(KEY_TALL_ARTWORK, true),
                    showQuickButtons = sp.getBoolean(KEY_SHOW_QUICK_BUTTONS, true),
                    keepScreenAwake = sp.getBoolean(KEY_KEEP_SCREEN_AWAKE, false),
                    artworkBlur = sp.getBoolean(KEY_ARTWORK_BLUR, true),
                    backgroundDarkness =
                        LockScreenLogic.clampBackgroundDarkness(
                            sp.getFloat(KEY_BACKGROUND_DARKNESS, LockScreenLogic.DEFAULT_DARKNESS),
                        ),
                    artworkSaturation =
                        LockScreenLogic.clampArtworkSaturation(
                            sp.getFloat(KEY_ARTWORK_SATURATION, LockScreenLogic.DEFAULT_SATURATION),
                        ),
                    clockFont = clockFont,
                    accentDateTint = sp.getBoolean(KEY_ACCENT_DATE_TINT, true),
                    showLyrics = sp.getBoolean(KEY_SHOW_LYRICS, true),
                    gestureControls = sp.getBoolean(KEY_GESTURE_CONTROLS, true),
                    showPlaybackControls = sp.getBoolean(KEY_SHOW_PLAYBACK_CONTROLS, true),
                    showSongInfo = sp.getBoolean(KEY_SHOW_SONG_INFO, true),
                    autoArtworkTransitions = sp.getBoolean(KEY_AUTO_TRANSITIONS, true),
                    reducedAnimations = sp.getBoolean(KEY_REDUCED_ANIMATIONS, false),
                    ambientDisplay = sp.getBoolean(KEY_AMBIENT_DISPLAY, false),
                )
            loaded = true
        }
    }

    fun update(
        context: Context,
        transform: (LockScreenSettings) -> LockScreenSettings,
    ) {
        ensureLoaded(context)
        val raw = transform(_settings.value)
        val next =
            raw.copy(
                backgroundDarkness = LockScreenLogic.clampBackgroundDarkness(raw.backgroundDarkness),
                artworkSaturation = LockScreenLogic.clampArtworkSaturation(raw.artworkSaturation),
            )
        _settings.value = next
        persist(context, next)
    }

    fun reset(context: Context, keepEnabled: Boolean = false) {
        val currentEnabled = if (keepEnabled) _settings.value.enabled else false
        val defaults = LockScreenSettings(enabled = currentEnabled)
        _settings.value = defaults
        persist(context, defaults)
    }

    fun resetAdvanced(context: Context) {
        val d = LockScreenSettings()
        update(context) {
            it.copy(
                artworkBlur = d.artworkBlur,
                backgroundDarkness = d.backgroundDarkness,
                artworkSaturation = d.artworkSaturation,
                clockFont = d.clockFont,
                accentDateTint = d.accentDateTint,
                showLyrics = d.showLyrics,
                gestureControls = d.gestureControls,
                showPlaybackControls = d.showPlaybackControls,
                showSongInfo = d.showSongInfo,
                autoArtworkTransitions = d.autoArtworkTransitions,
                reducedAnimations = d.reducedAnimations,
                ambientDisplay = d.ambientDisplay,
            )
        }
    }

    private fun persist(context: Context, s: LockScreenSettings) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit()
            .putBoolean(KEY_ENABLED, s.enabled)
            .putBoolean(KEY_SHOW_WHILE_PAUSED, s.showWhilePaused)
            .putString(KEY_CLOCK_STYLE, s.clockStyle.name)
            .putBoolean(KEY_ANIMATED_ARTWORK, s.animatedArtwork)
            .putBoolean(KEY_TALL_ARTWORK, s.tallArtwork)
            .putBoolean(KEY_SHOW_QUICK_BUTTONS, s.showQuickButtons)
            .putBoolean(KEY_KEEP_SCREEN_AWAKE, s.keepScreenAwake)
            .putBoolean(KEY_ARTWORK_BLUR, s.artworkBlur)
            .putFloat(KEY_BACKGROUND_DARKNESS, s.backgroundDarkness)
            .putFloat(KEY_ARTWORK_SATURATION, s.artworkSaturation)
            .putString(KEY_CLOCK_FONT, s.clockFont.name)
            .putBoolean(KEY_ACCENT_DATE_TINT, s.accentDateTint)
            .putBoolean(KEY_SHOW_LYRICS, s.showLyrics)
            .putBoolean(KEY_GESTURE_CONTROLS, s.gestureControls)
            .putBoolean(KEY_SHOW_PLAYBACK_CONTROLS, s.showPlaybackControls)
            .putBoolean(KEY_SHOW_SONG_INFO, s.showSongInfo)
            .putBoolean(KEY_AUTO_TRANSITIONS, s.autoArtworkTransitions)
            .putBoolean(KEY_REDUCED_ANIMATIONS, s.reducedAnimations)
            .putBoolean(KEY_AMBIENT_DISPLAY, s.ambientDisplay)
            .apply()
    }
}
