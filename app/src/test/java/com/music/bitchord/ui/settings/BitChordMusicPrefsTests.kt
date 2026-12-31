package com.music.bitchord.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BitChordMusicPrefsTests {
    @Test
    fun defaultsAreSensibleAndNonDestructive() {
        val d = BitChordMusicSettings()
        assertTrue(d.lyricsAutoScroll)
        assertTrue(d.lyricsWordByWord)
        assertTrue(d.lyricsSmoothSweep)
        assertTrue(d.lyricsBlurInactive)
        assertTrue(d.lyricsShowPreviewStrip)
        assertTrue(d.keepScreenOnLyrics)
        assertTrue(d.showAudioFidelityBadge)
        assertTrue(d.showVolumeSlider)
        assertTrue(d.showMoodChips)
        assertTrue(d.showRecentHistory)
        assertTrue(d.enableExternalSourceSearch)
        assertFalse(d.reduceDynamicBlur)
        assertFalse(d.keepScreenOnPlayer)
        assertFalse(d.lyricsDefaultTranslation)
        assertFalse(d.lyricsDefaultRomanization)
        assertEquals(BitChordMusicSettings.DEFAULT_LYRICS_FONT_SCALE, d.lyricsFontScale, 0.0001f)
    }

    @Test
    fun clampingHelpersGuardBoundsAndNaN() {
        assertEquals(BitChordMusicSettings.MIN_LYRICS_FONT_SCALE, BitChordMusicSettings.clampFontScale(0.2f), 0.0001f)
        assertEquals(BitChordMusicSettings.MAX_LYRICS_FONT_SCALE, BitChordMusicSettings.clampFontScale(3.0f), 0.0001f)
        assertEquals(BitChordMusicSettings.DEFAULT_LYRICS_FONT_SCALE, BitChordMusicSettings.clampFontScale(Float.NaN), 0.0001f)
        assertEquals(1.15f, BitChordMusicSettings.clampFontScale(1.15f), 0.0001f)

        assertEquals(BitChordMusicSettings.MIN_BACKDROP_DIM, BitChordMusicSettings.clampBackdropDim(-1f), 0.0001f)
        assertEquals(BitChordMusicSettings.MAX_BACKDROP_DIM, BitChordMusicSettings.clampBackdropDim(1.0f), 0.0001f)
        assertEquals(BitChordMusicSettings.DEFAULT_BACKDROP_DIM, BitChordMusicSettings.clampBackdropDim(Float.NaN), 0.0001f)

        assertEquals(BitChordMusicSettings.MIN_LYRICS_BACKDROP_DIM, BitChordMusicSettings.clampLyricsBackdropDim(0.01f), 0.0001f)
        assertEquals(BitChordMusicSettings.MAX_LYRICS_BACKDROP_DIM, BitChordMusicSettings.clampLyricsBackdropDim(0.99f), 0.0001f)
        assertEquals(BitChordMusicSettings.DEFAULT_LYRICS_BACKDROP_DIM, BitChordMusicSettings.clampLyricsBackdropDim(Float.NaN), 0.0001f)
    }
}
