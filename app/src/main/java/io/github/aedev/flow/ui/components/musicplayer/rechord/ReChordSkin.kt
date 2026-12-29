/*
 * ReChord skin definitions, per-stage appearance customization models, and preference
 * persistence for Yoink (Flow Nightly + BitChord + ReChord Hybrid).
 * Inspired by dabestakoh/ReChord (GPL-3.0) & TeamBitChord/BitChord (GPL-3.0).
 */
package io.github.aedev.flow.ui.components.musicplayer.rechord

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ReChordSkin(
    val title: String,
    val subtitle: String,
) {
    DEFAULT("Default", "Apple Music-style artwork & mesh"),
    VINYL("Vinyl", "Grooved disc & drag-to-scrub tonearm"),
    POSTER("Poster", "Curved arc & expressive lyrics"),
    TAPE_DECK("Tape Deck", "Dual-spool spinning cassette"),
    SPEAKER("Speaker", "Studio monitor cone driver"),
    FLOW_CLASSIC("Flow Classic", "Original Flow Nightly player"),
}

enum class ReChordVinylFinish(val label: String) {
    BLACK("Classic Black"),
    ALBUM("Album Tint"),
    GOLD("Gold Record"),
    RUBY("Ruby Wax"),
    COBALT("Cobalt Wax"),
    CREAM("Cream Wax"),
}

enum class ReChordVinylRpm(
    val label: String,
    val degPerSec: Float,
) {
    RPM_33("33⅓ RPM", 28f),
    RPM_45("45 RPM", 38f),
}

enum class ReChordTapeShell(val label: String) {
    OBSIDIAN("Obsidian"),
    SMOKE_CLEAR("Smoke Clear"),
    CREAM_RETRO("Cream Retro"),
    YOINK_LAVENDER("Yoink Lavender"),
}

enum class ReChordTapeSpoolStyle(
    val label: String,
    val toothCount: Int,
) {
    CLASSIC_6("6-Tooth", 6),
    CHROME_3("3-Slot", 3),
    MINIMAL("Minimal", 2),
}

enum class ReChordSpeakerCone(val label: String) {
    GRAPHITE("Graphite"),
    KEVLAR("Kevlar"),
    STUDIO_WHITE("Studio White"),
    ALBUM_TINT("Album Tint"),
}

enum class ReChordPosterArcHeight(
    val label: String,
    val leftYFraction: Float,
    val rightYFraction: Float,
) {
    COMPACT("Compact", 0.84f, 0.60f),
    BALANCED("Balanced", 0.95f, 0.70f),
    TALL("Tall", 0.98f, 0.80f),
}

enum class ReChordBackdropStyle(val label: String) {
    MESH("Artwork Mesh"),
    BLOBS("Smootherstep Blobs"),
    SOLID("Solid OLED Black"),
}

data class ReChordPlayerConfig(
    val skin: ReChordSkin = ReChordSkin.DEFAULT,
    val vinylFinish: ReChordVinylFinish = ReChordVinylFinish.BLACK,
    val vinylRpm: ReChordVinylRpm = ReChordVinylRpm.RPM_33,
    val vinylSheenEnabled: Boolean = true,
    val vinylTonearmAutoLift: Boolean = true,
    val tapeShell: ReChordTapeShell = ReChordTapeShell.OBSIDIAN,
    val tapeSpoolStyle: ReChordTapeSpoolStyle = ReChordTapeSpoolStyle.CLASSIC_6,
    val speakerCone: ReChordSpeakerCone = ReChordSpeakerCone.GRAPHITE,
    val speakerExcursion: Float = 1.0f,
    val posterArcHeight: ReChordPosterArcHeight = ReChordPosterArcHeight.BALANCED,
    val posterLyricScale: Float = 1.0f,
    val backdropStyle: ReChordBackdropStyle = ReChordBackdropStyle.MESH,
) {
    /** Returns a normalized copy with numeric slider values clamped to safe visual bounds. */
    fun clamped(): ReChordPlayerConfig =
        copy(
            speakerExcursion = speakerExcursion.coerceIn(0.4f, 1.6f),
            posterLyricScale = posterLyricScale.coerceIn(0.85f, 1.35f),
        )
}

/**
 * Lightweight SharedPreferences store for ReChord player identity & appearance settings.
 * Kept separate from Flow's Room v36 schema so migrations remain untouched.
 */
object ReChordPrefs {
    private const val PREFS_NAME = "yoink_rechord_player"
    private const val KEY_SKIN = "skin"
    private const val KEY_VINYL_FINISH = "vinyl_finish"
    private const val KEY_VINYL_RPM = "vinyl_rpm"
    private const val KEY_VINYL_SHEEN = "vinyl_sheen"
    private const val KEY_VINYL_AUTO_LIFT = "vinyl_auto_lift"
    private const val KEY_TAPE_SHELL = "tape_shell"
    private const val KEY_TAPE_SPOOL = "tape_spool"
    private const val KEY_SPEAKER_CONE = "speaker_cone"
    private const val KEY_SPEAKER_EXCURSION = "speaker_excursion"
    private const val KEY_POSTER_ARC = "poster_arc"
    private const val KEY_POSTER_LYRIC_SCALE = "poster_lyric_scale"
    private const val KEY_BACKDROP = "backdrop"

    private val _config = MutableStateFlow(ReChordPlayerConfig())
    val config: StateFlow<ReChordPlayerConfig> = _config.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context): ReChordPlayerConfig {
        if (loaded) return _config.value
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cfg =
            ReChordPlayerConfig(
                skin = enumOrDefault(sp.getString(KEY_SKIN, null), ReChordSkin.DEFAULT),
                vinylFinish = enumOrDefault(sp.getString(KEY_VINYL_FINISH, null), ReChordVinylFinish.BLACK),
                vinylRpm = enumOrDefault(sp.getString(KEY_VINYL_RPM, null), ReChordVinylRpm.RPM_33),
                vinylSheenEnabled = sp.getBoolean(KEY_VINYL_SHEEN, true),
                vinylTonearmAutoLift = sp.getBoolean(KEY_VINYL_AUTO_LIFT, true),
                tapeShell = enumOrDefault(sp.getString(KEY_TAPE_SHELL, null), ReChordTapeShell.OBSIDIAN),
                tapeSpoolStyle = enumOrDefault(sp.getString(KEY_TAPE_SPOOL, null), ReChordTapeSpoolStyle.CLASSIC_6),
                speakerCone = enumOrDefault(sp.getString(KEY_SPEAKER_CONE, null), ReChordSpeakerCone.GRAPHITE),
                speakerExcursion = sp.getFloat(KEY_SPEAKER_EXCURSION, 1.0f),
                posterArcHeight = enumOrDefault(sp.getString(KEY_POSTER_ARC, null), ReChordPosterArcHeight.BALANCED),
                posterLyricScale = sp.getFloat(KEY_POSTER_LYRIC_SCALE, 1.0f),
                backdropStyle = enumOrDefault(sp.getString(KEY_BACKDROP, null), ReChordBackdropStyle.MESH),
            ).clamped()
        _config.value = cfg
        loaded = true
        return cfg
    }

    fun updateConfig(
        context: Context,
        transform: (ReChordPlayerConfig) -> ReChordPlayerConfig,
    ) {
        val next = transform(_config.value).clamped()
        _config.value = next
        save(context, next)
    }

    fun updateSkin(
        context: Context,
        skin: ReChordSkin,
    ) = updateConfig(context) { it.copy(skin = skin) }

    fun updateVinylFinish(
        context: Context,
        finish: ReChordVinylFinish,
    ) = updateConfig(context) { it.copy(vinylFinish = finish) }

    fun updateBackdrop(
        context: Context,
        style: ReChordBackdropStyle,
    ) = updateConfig(context) { it.copy(backdropStyle = style) }

    private fun save(
        context: Context,
        cfg: ReChordPlayerConfig,
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SKIN, cfg.skin.name)
            .putString(KEY_VINYL_FINISH, cfg.vinylFinish.name)
            .putString(KEY_VINYL_RPM, cfg.vinylRpm.name)
            .putBoolean(KEY_VINYL_SHEEN, cfg.vinylSheenEnabled)
            .putBoolean(KEY_VINYL_AUTO_LIFT, cfg.vinylTonearmAutoLift)
            .putString(KEY_TAPE_SHELL, cfg.tapeShell.name)
            .putString(KEY_TAPE_SPOOL, cfg.tapeSpoolStyle.name)
            .putString(KEY_SPEAKER_CONE, cfg.speakerCone.name)
            .putFloat(KEY_SPEAKER_EXCURSION, cfg.speakerExcursion)
            .putString(KEY_POSTER_ARC, cfg.posterArcHeight.name)
            .putFloat(KEY_POSTER_LYRIC_SCALE, cfg.posterLyricScale)
            .putString(KEY_BACKDROP, cfg.backdropStyle.name)
            .apply()
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(
        name: String?,
        default: T,
    ): T = enumValues<T>().firstOrNull { it.name == name } ?: default
}
