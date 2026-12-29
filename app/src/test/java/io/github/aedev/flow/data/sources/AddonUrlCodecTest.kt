package io.github.aedev.flow.data.sources

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

class AddonUrlCodecTest {
    @Test
    fun `normalizes trailing slash query fragment and manifest suffix`() {
        assertEquals(
            "https://addon.example.com/v1",
            AddonUrlCodec.normalizeBaseUrl("https://addon.example.com/v1/manifest.json?foo=bar#baz"),
        )
        assertEquals(
            "https://addon.example.com",
            AddonUrlCodec.normalizeBaseUrl("  https://addon.example.com///  "),
        )
    }

    @Test
    fun `decodes direct https and custom addon schemes`() {
        val direct = AddonUrlCodec.decode("https://music.example.com/manifest.json")
        assertEquals("https://music.example.com", direct?.baseUrl)

        val yoink = AddonUrlCodec.decode("yoink-addon://https://music.example.com/api/")
        assertEquals("https://music.example.com/api", yoink?.baseUrl)

        val rechord = AddonUrlCodec.decode("rechord-addon://https://rc.example.com")
        assertEquals("https://rc.example.com", rechord?.baseUrl)

        val bitchord = AddonUrlCodec.decode("bitchord-addon://https://bc.example.com/manifest.json")
        assertEquals("https://bc.example.com", bitchord?.baseUrl)
    }

    @Test
    fun `decodes base64url json blobs in query hash and bare input`() {
        val json = """{"url":"https://hifi.example.com/manifest.json","name":"HiFi Hub","quality":"lossless"}"""
        val b64 = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray(Charsets.UTF_8))

        val fromQuery = AddonUrlCodec.decode("https://install.example.com/open?c=$b64")
        assertNotNull(fromQuery)
        assertEquals("https://hifi.example.com", fromQuery?.baseUrl)
        assertEquals("HiFi Hub", fromQuery?.name)
        assertEquals("lossless", fromQuery?.preferredQuality)

        val fromHash = AddonUrlCodec.decode("https://install.example.com/#$b64")
        assertEquals("https://hifi.example.com", fromHash?.baseUrl)

        val bare = AddonUrlCodec.decode(b64)
        assertEquals("https://hifi.example.com", bare?.baseUrl)
    }

    @Test
    fun `decodes raw json and rejects empty or invalid input`() {
        val raw = AddonUrlCodec.decode("""{"baseUrl":"https://raw.example.com/","name":"Raw"}""")
        assertEquals("https://raw.example.com", raw?.baseUrl)
        assertEquals("Raw", raw?.name)

        assertNull(AddonUrlCodec.decode(""))
        assertNull(AddonUrlCodec.decode("not-a-valid-addon"))
    }
}
