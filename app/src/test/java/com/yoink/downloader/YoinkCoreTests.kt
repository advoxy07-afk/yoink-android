package com.yoink.downloader

import com.yoink.downloader.core.AudioFormat
import com.yoink.downloader.core.CommandValidator
import com.yoink.downloader.core.FormatRecommender
import com.yoink.downloader.core.Formatters
import com.yoink.downloader.core.MediaKind
import com.yoink.downloader.core.RecommendationKind
import com.yoink.downloader.core.UrlUtils
import com.yoink.downloader.core.VideoContainer
import com.yoink.downloader.core.YtDlpFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YoinkCoreTests {

    @Test
    fun extractsAndValidatesUrls() {
        val raw = "Check this out https://youtu.be/dQw4w9WgXcQ!"
        val extracted = UrlUtils.extractFirstUrl(raw)
        assertEquals("https://youtu.be/dQw4w9WgXcQ", extracted)
        assertTrue(UrlUtils.isValidMediaUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(UrlUtils.isValidMediaUrl("javascript:alert(1)"))
        assertFalse(UrlUtils.isValidMediaUrl("not a url"))
        assertEquals("YouTube Shorts", UrlUtils.detectPlatform("https://youtube.com/shorts/abc12345678"))
        assertEquals("Instagram Reels", UrlUtils.detectPlatform("https://www.instagram.com/reel/C8abc/"))
    }

    @Test
    fun recommendsBalancedFormatAndOnlyUsesAvailableResolutions() {
        val sampleFormats = listOf(
            YtDlpFormat(formatId = "137", ext = "mp4", vcodec = "avc1", acodec = "none", height = 1080, filesize = 40_000_000L),
            YtDlpFormat(formatId = "136", ext = "mp4", vcodec = "avc1", acodec = "none", height = 720, filesize = 20_000_000L),
            YtDlpFormat(formatId = "134", ext = "mp4", vcodec = "avc1", acodec = "none", height = 360, filesize = 8_000_000L),
            YtDlpFormat(formatId = "140", ext = "m4a", vcodec = "none", acodec = "mp4a", abr = 128.0, filesize = 3_000_000L),
        )
        val choices = FormatRecommender.buildChoices(sampleFormats, VideoContainer.MP4, AudioFormat.M4A)
        assertEquals(RecommendationKind.RECOMMENDED, choices.first().recommendation)
        assertEquals(1080, choices.first().height)
        assertFalse(choices.any { it.height == 2160 }) // Never invent unavailable 4K!
        assertTrue(choices.any { it.kind == MediaKind.AUDIO })
    }

    @Test
    fun blocksUnsafeCustomCommandTemplates() {
        assertTrue(CommandValidator.validateAndTokenize("--embed-metadata --split-chapters") is CommandValidator.ValidationResult.Valid)
        assertTrue(CommandValidator.validateAndTokenize("--exec 'rm -rf /'") is CommandValidator.ValidationResult.Invalid)
        assertTrue(CommandValidator.validateAndTokenize("--embed-subs && echo hi") is CommandValidator.ValidationResult.Invalid)
        assertTrue(CommandValidator.validateAndTokenize("--cookies-from-browser chrome") is CommandValidator.ValidationResult.Invalid)
    }

    @Test
    fun formatsBytesDurationsAndEta() {
        assertEquals("1.0 KB", Formatters.formatBytes(1024))
        assertEquals("3:33", Formatters.formatDuration(213))
        assertEquals("1:01:05", Formatters.formatDuration(3665))
        assertEquals("2m 5s", Formatters.formatEta(125))
        assertEquals("4K", Formatters.resolutionBadge(2160))
    }
}
