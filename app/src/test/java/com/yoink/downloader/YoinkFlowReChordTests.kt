package com.yoink.downloader

import com.yoink.downloader.innertube.YouTubeInnerTubeService
import com.yoink.downloader.innertube.YtMusicItem
import com.yoink.downloader.innertube.YtMusicItemType
import com.yoink.downloader.innertube.YtVideo
import com.yoink.downloader.lyrics.LyricClock
import com.yoink.downloader.lyrics.TtmlParser
import com.yoink.downloader.playback.EqPresets
import com.yoink.downloader.playback.MediaSourceType
import com.yoink.downloader.playback.PlaybackMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YoinkFlowReChordTests {

    @Test
    fun parsesDescriptionChaptersAccurately() {
        val desc = """
            Intro music and overview.
            0:00 Opening
            1:15 Architecture Tour
            1:02:30 Final Demo & QA
        """.trimIndent()
        val chapters = YouTubeInnerTubeService.parseChaptersFromDescription(desc)
        assertEquals(3, chapters.size)
        assertEquals(0L, chapters[0].startMs)
        assertEquals("Opening", chapters[0].title)
        assertEquals(75_000L, chapters[1].startMs)
        assertEquals(3_750_000L, chapters[2].startMs)
    }

    @Test
    fun parsesTtmlSyncedLyrics() {
        val xml = """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body><div>
                <p begin="00:00:05.500" end="00:00:09.000">Hello world</p>
                <p begin="10.2s" end="14.0s">Second line</p>
              </div></body>
            </tt>
        """.trimIndent()
        val parsed = TtmlParser.parse(xml)
        assertNotNull(parsed)
        assertTrue(parsed!!.isSynced)
        assertEquals(2, parsed.lines.size)
        assertEquals(5_500L, parsed.lines[0].timestampMs)
        assertEquals("Hello world", parsed.lines[0].text)
        assertEquals(10_200L, parsed.lines[1].timestampMs)
        assertEquals(0, parsed.activeIndex(6_000L))
        assertEquals(1, parsed.activeIndex(10_500L))
    }

    @Test
    fun lyricClockStaysMonotonicAndExtrapolates() {
        val clock = LyricClock()
        clock.sync(reportedPositionMs = 10_000L, playing = true, rate = 1.0f, nowNano = 1_000_000_000L)
        val after500ms = clock.currentMs(nowNano = 1_500_000_000L)
        assertEquals(10_500L, after500ms)
        // Slight backward jitter should NOT pull playhead backwards
        clock.sync(reportedPositionMs = 10_420L, playing = true, rate = 1.0f, nowNano = 1_500_000_000L)
        assertTrue(clock.currentMs(nowNano = 1_500_000_000L) >= 10_500L)
        // Big seek resets immediately
        clock.sync(reportedPositionMs = 45_000L, playing = true, rate = 1.0f, nowNano = 2_000_000_000L)
        assertEquals(45_000L, clock.currentMs(nowNano = 2_000_000_000L))
    }

    @Test
    fun eqPresetsRoundTripCsv() {
        val csv = EqPresets.formatBands(EqPresets.ALL.first { it.name == "Rock" }.bandsMb)
        val parsed = EqPresets.parseBands(csv)
        assertEquals(listOf(450, 200, -150, 250, 450), parsed)
    }

    @Test
    fun unifiedMediaItemsWrapVideoAndMusicCleanly() {
        val vid = PlaybackMediaItem.fromYtVideo(
            YtVideo(id = "dQw4w9WgXcQ", title = "Demo Video", channelName = "Creator", durationSeconds = 213)
        )
        assertEquals(MediaSourceType.YOUTUBE_VIDEO, vid.sourceType)
        assertTrue(vid.isOnline)
        assertTrue(vid.isVideo)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", vid.watchUrl)

        val song = PlaybackMediaItem.fromYtMusic(
            YtMusicItem(id = "abc12345678", type = YtMusicItemType.SONG, title = "Track", subtitle = "Artist", artistName = "Artist", durationSeconds = 180)
        )
        assertEquals(MediaSourceType.YOUTUBE_MUSIC, song.sourceType)
        assertTrue(song.isOnline)
        assertEquals(false, song.isVideo)
        assertEquals("https://music.youtube.com/watch?v=abc12345678", song.watchUrl)
    }
}
