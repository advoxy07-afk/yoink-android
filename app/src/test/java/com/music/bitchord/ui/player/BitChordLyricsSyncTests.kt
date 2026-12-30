package com.music.bitchord.ui.player

import io.github.aedev.flow.data.lyrics.LyricsEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BitChordLyricsSyncTests {
    @Test
    fun wordFillFractionInterpolatesSmoothlyAndGuardsInvalidWindows() {
        assertEquals(0f, BitChordLyricsSync.wordFillFraction(900L, 1_000L, 1_500L), 0.0001f)
        assertEquals(0f, BitChordLyricsSync.wordFillFraction(1_000L, 1_000L, 1_500L), 0.0001f)
        assertEquals(0.5f, BitChordLyricsSync.wordFillFraction(1_250L, 1_000L, 1_500L), 0.0001f)
        assertEquals(1f, BitChordLyricsSync.wordFillFraction(1_500L, 1_000L, 1_500L), 0.0001f)
        assertEquals(1f, BitChordLyricsSync.wordFillFraction(2_000L, 1_000L, 1_500L), 0.0001f)
        // Zero or inverted word duration falls back cleanly to binary state
        assertEquals(0f, BitChordLyricsSync.wordFillFraction(999L, 1_000L, 1_000L), 0.0001f)
        assertEquals(1f, BitChordLyricsSync.wordFillFraction(1_000L, 1_000L, 1_000L), 0.0001f)
        assertEquals(1f, BitChordLyricsSync.wordFillFraction(1_200L, 1_000L, 800L), 0.0001f)
    }

    @Test
    fun isSeekJumpDistinguishesPlaybackFromScrubs() {
        assertFalse(BitChordLyricsSync.isSeekJump(10_000L, 10_016L))
        assertFalse(BitChordLyricsSync.isSeekJump(10_000L, 11_000L))
        assertTrue(BitChordLyricsSync.isSeekJump(10_000L, 11_500L))
        assertTrue(BitChordLyricsSync.isSeekJump(20_000L, 5_000L))
    }

    @Test
    fun shouldScrollToActiveRespectsUserBrowsingAndAutoScrollToggle() {
        assertTrue(
            BitChordLyricsSync.shouldScrollToActive(
                activeIndex = 3,
                lastScrolledIndex = 2,
                lineCount = 10,
                userBrowsing = false,
                autoScrollEnabled = true,
            ),
        )
        assertFalse(
            BitChordLyricsSync.shouldScrollToActive(
                activeIndex = 3,
                lastScrolledIndex = 3,
                lineCount = 10,
                userBrowsing = false,
                autoScrollEnabled = true,
            ),
        )
        assertFalse(
            BitChordLyricsSync.shouldScrollToActive(
                activeIndex = 3,
                lastScrolledIndex = 2,
                lineCount = 10,
                userBrowsing = true,
                autoScrollEnabled = true,
            ),
        )
        assertFalse(
            BitChordLyricsSync.shouldScrollToActive(
                activeIndex = 3,
                lastScrolledIndex = 2,
                lineCount = 10,
                userBrowsing = false,
                autoScrollEnabled = false,
            ),
        )
        assertFalse(
            BitChordLyricsSync.shouldScrollToActive(
                activeIndex = -1,
                lastScrolledIndex = -1,
                lineCount = 10,
                userBrowsing = false,
                autoScrollEnabled = true,
            ),
        )
        assertEquals(0, BitChordLyricsSync.scrollTargetIndex(0))
        assertEquals(0, BitChordLyricsSync.scrollTargetIndex(1))
        assertEquals(4, BitChordLyricsSync.scrollTargetIndex(5))
    }

    @Test
    fun splitPlainLyricsTrimsAndSkipsBlanks() {
        val parsed = BitChordLyricsSync.splitPlainLyrics("  Line one \n\n   \nLine two\n\tLine three  ")
        assertEquals(listOf("Line one", "Line two", "Line three"), parsed)
        assertEquals(emptyList<String>(), BitChordLyricsSync.splitPlainLyrics(null))
        assertEquals(emptyList<String>(), BitChordLyricsSync.splitPlainLyrics("   \n  "))
    }

    @Test
    fun formatOffsetLabelShowsExpectedSignAndPrecision() {
        assertEquals("0.0s", BitChordLyricsSync.formatOffsetLabel(0L))
        assertEquals("+0.2s", BitChordLyricsSync.formatOffsetLabel(200L))
        assertEquals("+1.5s", BitChordLyricsSync.formatOffsetLabel(1_500L))
        assertEquals("-0.5s", BitChordLyricsSync.formatOffsetLabel(-500L))
    }

    @Test
    fun formatShareLyricsTextBuildsCleanPayload() {
        val lines =
            listOf(
                LyricsEntry(time = 0L, text = "First line"),
                LyricsEntry(time = 2_000L, text = "   "),
                LyricsEntry(time = 4_000L, text = "Second line"),
            )
        val shared = BitChordLyricsSync.formatShareLyricsText("Night Drive", "Synth Artist", lines, null)
        assertTrue(shared.startsWith("Night Drive — Synth Artist\n\nFirst line\nSecond line\n"))
        assertTrue(shared.endsWith("Shared from Yoink"))

        val plainOnly = BitChordLyricsSync.formatShareLyricsText("Track", "", emptyList(), "Alpha\nBeta", maxLines = 1)
        assertTrue(plainOnly.startsWith("Track\n\nAlpha\n"))
        assertFalse(plainOnly.contains("Beta"))
    }
}
