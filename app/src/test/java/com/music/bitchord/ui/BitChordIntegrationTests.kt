package com.music.bitchord.ui

import com.music.bitchord.ui.graphics.FADE_CURVE_STOPS
import com.music.bitchord.ui.graphics.smootherStep
import com.music.bitchord.ui.home.BitChordMusicTab
import com.music.bitchord.ui.player.boxBlurPass
import com.music.bitchord.ui.player.formatBitChordRemaining
import com.music.bitchord.ui.player.formatBitChordTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BitChordIntegrationTests {
    @Test
    fun smootherStepEndpointsAndMidpoint() {
        assertEquals(0f, smootherStep(-1f), 0.0001f)
        assertEquals(0f, smootherStep(0f), 0.0001f)
        assertEquals(0.5f, smootherStep(0.5f), 0.0001f)
        assertEquals(1f, smootherStep(1f), 0.0001f)
        assertEquals(1f, smootherStep(2f), 0.0001f)
        assertTrue(FADE_CURVE_STOPS >= 12)
    }

    @Test
    fun timeFormattingMatchesBitChordConvention() {
        assertEquals("0:00", formatBitChordTime(0L))
        assertEquals("3:05", formatBitChordTime(185_000L))
        assertEquals("-0:00", formatBitChordRemaining(0L, 0L))
        assertEquals("-1:05", formatBitChordRemaining(120_000L, 185_000L))
        assertEquals("-0:00", formatBitChordRemaining(200_000L, 185_000L))
    }

    @Test
    fun musicExperienceHasFiveExpectedTabs() {
        assertEquals(
            listOf("Home", "Explore", "Radio", "Library", "Search"),
            BitChordMusicTab.entries.map { it.label },
        )
    }

    @Test
    fun boxBlurPreservesSolidColor() {
        val solid = 0xFF663399.toInt()
        val src = IntArray(16 * 16) { solid }
        val dst = IntArray(16 * 16)
        boxBlurPass(src, dst, 16, 16, radius = 2, horizontal = true)
        assertTrue(dst.all { it == solid })
    }
}
