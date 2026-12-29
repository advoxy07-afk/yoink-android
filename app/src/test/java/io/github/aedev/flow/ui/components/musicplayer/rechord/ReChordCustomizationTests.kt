package io.github.aedev.flow.ui.components.musicplayer.rechord

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReChordCustomizationTests {
    @Test
    fun `clamps speaker excursion and poster lyric scale to safe visual bounds`() {
        val tooLow =
            ReChordPlayerConfig(
                speakerExcursion = -2f,
                posterLyricScale = 0.1f,
            ).clamped()
        assertEquals(0.4f, tooLow.speakerExcursion, 0.0001f)
        assertEquals(0.85f, tooLow.posterLyricScale, 0.0001f)

        val tooHigh =
            ReChordPlayerConfig(
                speakerExcursion = 9.0f,
                posterLyricScale = 4.0f,
            ).clamped()
        assertEquals(1.6f, tooHigh.speakerExcursion, 0.0001f)
        assertEquals(1.35f, tooHigh.posterLyricScale, 0.0001f)
    }

    @Test
    fun `all stage enums expose non-blank labels and sane geometry values`() {
        assertTrue(ReChordVinylRpm.RPM_45.degPerSec > ReChordVinylRpm.RPM_33.degPerSec)
        ReChordTapeShell.entries.forEach { assertTrue(it.label.isNotBlank()) }
        ReChordTapeSpoolStyle.entries.forEach { assertTrue(it.toothCount >= 2) }
        ReChordSpeakerCone.entries.forEach { assertTrue(it.label.isNotBlank()) }
        ReChordPosterArcHeight.entries.forEach {
            assertTrue(it.leftYFraction in 0.5f..1.0f)
            assertTrue(it.rightYFraction in 0.4f..1.0f)
        }
        ReChordBackdropStyle.entries.forEach { assertTrue(it.label.isNotBlank()) }
    }
}
