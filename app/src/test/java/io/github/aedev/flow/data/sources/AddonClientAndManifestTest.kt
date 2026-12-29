package io.github.aedev.flow.data.sources

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonClientAndManifestTest {
    private val sampleConfig =
        SourceConfig(
            id = "addon_test",
            kind = SourceKind.ADDON,
            name = "Test HiFi Addon",
            baseUrl = "https://hifi.example.com",
            allowDownloads = true,
        )

    @Test
    fun `manifest playability requires id and search resource when specified`() {
        assertTrue(AddonManifest(id = "hifi", name = "HiFi", resources = listOf("search", "stream")).isPlayable)
        assertTrue(AddonManifest(id = "hifi", name = "HiFi", resources = emptyList()).isPlayable)
        assertFalse(AddonManifest(id = "", name = "Missing").isPlayable)
        assertFalse(AddonManifest(id = "lyrics-only", name = "Lyrics", resources = listOf("lyrics")).isPlayable)
    }

    @Test
    fun `classifies lossless and hi-res streams honestly`() {
        val hiRes =
            AddonClient.parseAddonStream(
                sampleConfig,
                AddonStream(
                    url = "https://cdn.example.com/track.flac",
                    codec = "flac",
                    container = "flac",
                    sampleRate = 96_000,
                    bitDepth = 24,
                ),
            )
        assertEquals(AudioQualityTier.HI_RES_LOSSLESS, hiRes.qualityTier)
        assertTrue(hiRes.qualityTier.isLossless)

        val cdLossless =
            AddonClient.parseAddonStream(
                sampleConfig,
                AddonStream(
                    url = "https://cdn.example.com/cd.flac",
                    mimeType = "audio/flac",
                    sampleRate = 44_100,
                    bitDepth = 16,
                ),
            )
        assertEquals(AudioQualityTier.LOSSLESS, cdLossless.qualityTier)
    }

    @Test
    fun `never classifies lossy mp3 or aac streams as lossless even if label claims lossless`() {
        val misleading =
            AddonClient.parseAddonStream(
                sampleConfig,
                AddonStream(
                    url = "https://cdn.example.com/song.mp3",
                    codec = "mp3",
                    container = "mp3",
                    mimeType = "audio/mpeg",
                    audioQuality = "LOSSLESS",
                    bitrate = 320,
                ),
            )
        assertFalse(misleading.qualityTier.isLossless)
        assertEquals(AudioQualityTier.HIGH_QUALITY, misleading.qualityTier)
    }

    @Test(expected = SecurityException::class)
    fun `refuses encrypted DRM addon streams`() {
        AddonClient.parseAddonStream(
            sampleConfig,
            AddonStream(
                url = "https://cdn.example.com/drm.mp4",
                codec = "flac",
                encrypted = true,
            ),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `refuses cleartext remote addon stream URLs`() {
        AddonClient.parseAddonStream(
            sampleConfig,
            AddonStream(
                url = "http://public-cdn.example.com/track.flac",
                codec = "flac",
            ),
        )
    }

    @Test
    fun `jiosaavn parser strictly labels streams lossy`() {
        val saavnCfg = SourceConfig(id = "builtin_jiosaavn", kind = SourceKind.JIOSAAVN, name = "JioSaavn", enabled = true, preferredQuality = "320")
        val raw = """{"results":[{"id":"abc123","title":"Rock &amp; Roll","subtitle":"Artist","image":"http://c.saavncdn.com/150x150.jpg","more_info":{"album":"LP","duration":"200"}}]}"""
        val hits = JioSaavnSource.parseSearchResults(saavnCfg, raw)
        assertEquals(1, hits.size)
        assertEquals("Rock & Roll", hits[0].title)
        assertFalse(hits[0].advertisedQuality.isLossless)
        assertEquals("https://c.saavncdn.com/500x500.jpg", hits[0].artworkUrl)
    }
}
