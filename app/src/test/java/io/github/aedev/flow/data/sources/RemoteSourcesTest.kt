package io.github.aedev.flow.data.sources

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteSourcesTest {
    @Test
    fun `source media id round-trips safely`() {
        val encoded = SourceMediaIds.encode("jellyfin_1234", "item:abc/def")
        assertTrue(SourceMediaIds.isExternal(encoded))
        assertFalse(SourceMediaIds.isExternal("dQw4w9WgXcQ"))
        val decoded = SourceMediaIds.decode(encoded)
        assertEquals("jellyfin_1234" to "item:abc/def", decoded)
        assertNull(SourceMediaIds.decode("yoink-src:bad"))
    }

    @Test
    fun `jellyfin parses hi-res flac items honestly`() {
        val cfg = SourceConfig("jf1", SourceKind.JELLYFIN, "Home Jellyfin", "http://192.168.1.20:8096", userId = "u1")
        val raw =
            """{"Items":[{"Id":"itm1","Name":"Blue Note","Artists":["Miles"],"Album":"Kind","RunTimeTicks":3000000000,"Container":"flac","MediaSources":[{"MediaStreams":[{"Type":"Audio","Codec":"flac","SampleRate":96000,"BitDepth":24}]}]}]}"""
        val hits = JellyfinMusicClient.parseSearchResults(cfg, "http://192.168.1.20:8096", raw)
        assertEquals(1, hits.size)
        assertEquals(AudioQualityTier.HI_RES_LOSSLESS, hits[0].advertisedQuality)
        assertEquals(300, hits[0].durationSec)
    }

    @Test
    fun `webdav parses propfind xml safely and identifies audio files`() {
        val xml =
            """<?xml version="1.0"?><d:multistatus xmlns:d="DAV:">
               <d:response><d:href>/music/Artist/01%20Song.flac</d:href><d:propstat><d:prop><d:resourcetype/><d:getcontentlength>32000000</d:getcontentlength></d:prop></d:propstat></d:response>
               <d:response><d:href>/music/Subfolder/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
               </d:multistatus>"""
        val entries = WebDavMusicClient.parsePropfindResponse("https://dav.example.com/music", xml)
        assertEquals(2, entries.size)
        assertFalse(entries[0].isDirectory)
        assertTrue(WebDavMusicClient.isSupportedAudioFile(entries[0].fileName))
        assertEquals(AudioQualityTier.LOSSLESS, WebDavMusicClient.qualityTierForExtension("flac"))
        assertTrue(entries[1].isDirectory)
    }

    @Test
    fun `qobuz request signature and credential packing work deterministically`() {
        val packed = QobuzMusicClient.packSecret("sec123", "tok456")
        val creds = QobuzMusicClient.unpackCredentials("app999", packed)
        assertTrue(creds.isComplete)
        assertEquals("sec123", creds.appSecret)
        assertEquals("tok456", creds.userAuthToken)
        assertEquals(27, QobuzMusicClient.qualityToFormatId("max"))
        assertEquals(6, QobuzMusicClient.qualityToFormatId("lossless"))
        val sig = QobuzMusicClient.computeRequestSig(27, "12345", "1700000000", "sec123")
        assertEquals(32, sig.length)
    }

    @Test
    fun `spine module index parses tags and labels arrays`() {
        val raw = """{"modules":[{"id":"m1","name":"LosslessMod","version":"2.0","labels":["FLAC","HiRes"],"type":"ADDON","download":"https://m.example.com/manifest.json"}]}"""
        val mods = SpineModuleIndexClient.parseIndex(raw)
        assertEquals(1, mods.size)
        assertTrue(mods[0].isLosslessDeclared)
        assertTrue(mods[0].isHttpAddonCompatible)
    }
}
