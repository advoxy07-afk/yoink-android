/*
 * ReChord skin definitions and preference persistence for Yoink (Flow Nightly + ReChord Hybrid).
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

enum class ReChordBackdropStyle(val label: String) {
    MESH("Artwork Mesh"),
    BLOBS("Smootherstep Blobs"),
    SOLID("Solid Dark"),
}

data class ReChordPlayerConfig(
    val skin: ReChordSkin = ReChordSkin.DEFAULT,
    val vinylFinish: ReChordVinylFinish = ReChordVinylFinish.BLACK,
    val backdropStyle: ReChordBackdropStyle = ReChordBackdropStyle.MESH,
)

/**
 * Lightweight SharedPreferences store for ReChord player identity settings.
 * Kept separate from Flow's Room v36 schema so migrations remain untouched.
 */
object ReChordPrefs {
    private const val PREFS_NAME = "yoink_rechord_player"
    private const val KEY_SKIN = "skin"
    private const val KEY_VINYL_FINISH = "vinyl_finish"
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
                skin = ReChordSkin.entries.firstOrNull { it.name == sp.getString(KEY_SKIN, null) } ?: ReChordSkin.DEFAULT,
                vinylFinish =
                    ReChordVinylFinish.entries.firstOrNull { it.name == sp.getString(KEY_VINYL_FINISH, null) }
                        ?: ReChordVinylFinish.BLACK,
                backdropStyle =
                    ReChordBackdropStyle.entries.firstOrNull { it.name == sp.getString(KEY_BACKDROP, null) }
                        ?: ReChordBackdropStyle.MESH,
            )
        _config.value = cfg
        loaded = true
        return cfg
    }

    fun updateSkin(
        context: Context,
        skin: ReChordSkin,
    ) {
        val next = _config.value.copy(skin = skin)
        _config.value = next
        save(context, next)
    }

    fun updateVinylFinish(
        context: Context,
        finish: ReChordVinylFinish,
    ) {
        val next = _config.value.copy(vinylFinish = finish)
        _config.value = next
        save(context, next)
    }

    fun updateBackdrop(
        context: Context,
        style: ReChordBackdropStyle,
    ) {
        val next = _config.value.copy(backdropStyle = style)
        _config.value = next
        save(context, next)
    }

    private fun save(
        context: Context,
        cfg: ReChordPlayerConfig,
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SKIN, cfg.skin.name)
            .putString(KEY_VINYL_FINISH, cfg.vinylFinish.name)
            .putString(KEY_BACKDROP, cfg.backdropStyle.name)
            .apply()
    }
}
