package com.music.bitchord.ui.player

import io.github.aedev.flow.data.lyrics.LyricsEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BitChordLyricsIOTest {
    @Test
    fun parseLrcHandlesStandardMsMultiTimestampsOffsetAndUnicode() {
        val raw =
            """
            [ti:Night Drive]
            [ar:Synth Artist]
            [offset:500]
            [00:01.20]First line
            [00:05.125][00:20.00]Chorus repeated
            [00:03.00]東京の夜 (Unicode)
            [00:99.00]Invalid seconds ignored
            not a timestamp line
            """.trimIndent()

        val parsed = BitChordLyricsIO.parseLrcInput(raw)
        assertEquals(4, parsed.size)
        // Sorted with +500ms offset applied
        assertEquals(1_700L, parsed[0].time)
        assertEquals("First line", parsed[0].text)
        assertEquals(3_500L, parsed[1].time)
        assertEquals("東京の夜 (Unicode)", parsed[1].text)
        assertEquals(5_625L, parsed[2].time)
        assertEquals("Chorus repeated", parsed[2].text)
        assertEquals(20_500L, parsed[3].time)
        assertEquals("Chorus repeated", parsed[3].text)
    }

    @Test
    fun parseLrcClampsNegativeOffsetAndHandlesBlankInput() {
        assertTrue(BitChordLyricsIO.parseLrcInput("   \n\t ").isEmpty())
        val parsed = BitChordLyricsIO.parseLrcInput("[offset:-5000]\n[00:02.00]Early")
        assertEquals(1, parsed.size)
        assertEquals(0L, parsed[0].time)
    }

    @Test
    fun formatLrcExportAndFilenameAreClean() {
        val exported =
            BitChordLyricsIO.formatLrcExport(
                syncedLines = listOf(LyricsEntry(time = 65_430L, text = "Hello world")),
                plainLyrics = null,
                title = "Midnight",
                artist = "Artist",
            )
        assertTrue(exported.contains("[ti:Midnight]"))
        assertTrue(exported.contains("[ar:Artist]"))
        assertTrue(exported.contains("[01:05.43]Hello world"))

        val file = BitChordLyricsIO.buildExportFilename("Song: Live / Cut?", "AC/DC")
        assertTrue(file.endsWith(".lrc"))
        assertFalse(file.contains('/'))
        assertFalse(file.contains(':'))
        assertFalse(file.contains('?'))
    }
}
