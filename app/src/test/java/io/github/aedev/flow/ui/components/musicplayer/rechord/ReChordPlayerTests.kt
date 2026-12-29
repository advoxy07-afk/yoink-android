package io.github.aedev.flow.ui.components.musicplayer.rechord

import io.github.aedev.flow.data.lyrics.LyricsEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReChordPlayerTests {
    @Test
    fun lyricClockIsMonotonicAndResetsOnSeek() {
        val clock = ReChordLyricClock()
        clock.sync(reportedPositionMs = 20_000L, playing = true, playbackRate = 1.0f, nowNanos = 1_000_000_000L)
        assertEquals(20_500L, clock.currentMs(nowNanos = 1_500_000_000L))
        // Minor backward polling jitter must never jump the playhead back.
        clock.sync(reportedPositionMs = 20_420L, playing = true, playbackRate = 1.0f, nowNanos = 1_500_000_000L)
        assertTrue(clock.currentMs(nowNanos = 1_500_000_000L) >= 20_500L)
        // Explicit seek discontinuity resets immediately.
        clock.sync(reportedPositionMs = 60_000L, playing = true, playbackRate = 1.0f, nowNanos = 2_000_000_000L, discontinuity = true)
        assertEquals(60_000L, clock.currentMs(nowNanos = 2_000_000_000L))
    }

    @Test
    fun findsActiveLyricWithOffset() {
        val lines =
            listOf(
                LyricsEntry(time = 5_000L, text = "First"),
                LyricsEntry(time = 10_000L, text = "Second"),
                LyricsEntry(time = 18_500L, text = "Third"),
            )
        assertEquals(-1, findActiveLyricIndex(lines, 4_000L))
        assertEquals(0, findActiveLyricIndex(lines, 5_000L))
        assertEquals(1, findActiveLyricIndex(lines, 12_000L))
        assertEquals(2, findActiveLyricIndex(lines, 18_000L, offsetMs = 600L))
        assertEquals(1, findActiveLyricIndex(lines, 18_000L, offsetMs = -500L))
    }

    @Test
    fun posterWordScalesEmphasizesShortestWordAndTrimsLongWords() {
        val scales = posterWordScales(listOf("Everlasting", "day", "illuminates"))
        assertEquals(3, scales.size)
        assertTrue("Long word should shrink", scales[0] < 0.9f)
        assertTrue("Short word (>=3 chars) should emphasize", scales[1] > 1.2f)
        assertTrue("Long word should shrink", scales[2] < 0.9f)
    }

    @Test
    fun rechordSkinsIncludeAllSignatureModes() {
        val names = ReChordSkin.entries.map { it.name }.toSet()
        assertTrue(names.contains("DEFAULT"))
        assertTrue(names.contains("VINYL"))
        assertTrue(names.contains("POSTER"))
        assertTrue(names.contains("TAPE_DECK"))
        assertTrue(names.contains("SPEAKER"))
        assertTrue(names.contains("FLOW_CLASSIC"))
    }
}
