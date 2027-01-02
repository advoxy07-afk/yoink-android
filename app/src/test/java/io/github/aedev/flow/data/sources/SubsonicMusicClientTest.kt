package io.github.aedev.flow.data.sources

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubsonicMusicClientTest {
    @Test
    fun computeAuthTokenMatchesSubsonicMd5Spec() {
        // Known Subsonic spec vector: md5("sesame" + "c19b2d") = "26719a1196d2a940705a59634eb18eab"
        assertEquals("26719a1196d2a940705a59634eb18eab", SubsonicMusicClient.computeAuthToken("sesame", "c19b2d"))
    }

    @Test
    fun buildEndpointUrlNeverIncludesPlaintextPassword() {
        val url =
            SubsonicMusicClient.buildEndpointUrl(
                baseUrl = "https://music.example.com/",
                endpoint = "search3",
                username = "alex",
                password = "super-secret-password",
                extraParams = mapOf("query" to "midnight city"),
                salt = "abcdef01",
            )
        assertTrue(url.startsWith("https://music.example.com/rest/search3.view?"))
        assertTrue(url.contains("u=alex"))
        assertTrue(url.contains("s=abcdef01"))
        assertTrue(url.contains("v=1.16.1"))
        assertTrue(url.contains("c=Yoink"))
        assertTrue(url.contains("f=json"))
        assertFalse(url.contains("super-secret-password"))
        assertFalse(url.contains("p="))
    }

    @Test
    fun classifyQualityIsHonestForLosslessHiResAndLossy() {
        assertEquals(AudioQualityTier.HI_RES_LOSSLESS, SubsonicMusicClient.classifyQuality("flac", 96_000, 24, 3000))
        assertEquals(AudioQualityTier.HI_RES_LOSSLESS, SubsonicMusicClient.classifyQuality("flac", 44_100, 24, 1500))
        assertEquals(AudioQualityTier.LOSSLESS, SubsonicMusicClient.classifyQuality("flac", 44_100, 16, 900))
        assertEquals(AudioQualityTier.LOSSLESS, SubsonicMusicClient.classifyQuality("alac", 44_100, 16, 900))
        assertEquals(AudioQualityTier.HIGH_QUALITY, SubsonicMusicClient.classifyQuality("mp3", 44_100, 0, 320))
        assertEquals(AudioQualityTier.STANDARD, SubsonicMusicClient.classifyQuality("opus", 48_000, 0, 128))
        assertEquals(AudioQualityTier.UNKNOWN, SubsonicMusicClient.classifyQuality("bin", 0, 0, 0))
    }
}
