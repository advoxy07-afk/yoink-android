package io.github.aedev.flow.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CleartextGuardTest {
    @Test
    fun `allows https for public remote hosts`() {
        assertTrue(CleartextGuard.isAllowedUrl("https://addon.example.com/manifest.json"))
        assertTrue(CleartextGuard.isAllowedUrl("https://music.yoink.app:8443/search?q=test"))
    }

    @Test
    fun `blocks http for public remote hosts`() {
        assertFalse(CleartextGuard.isAllowedUrl("http://addon.example.com/manifest.json"))
        assertFalse(CleartextGuard.isAllowedUrl("http://8.8.8.8/stream/1"))
        assertFalse(CleartextGuard.isAllowedUrl("http://172.32.0.1/stream/1"))
        assertFalse(CleartextGuard.isAllowedUrl("http://192.169.1.10/stream/1"))
    }

    @Test
    fun `allows http for loopback and rfc1918 lan hosts`() {
        assertTrue(CleartextGuard.isAllowedUrl("http://localhost:8080/manifest.json"))
        assertTrue(CleartextGuard.isAllowedUrl("http://127.0.0.1:4040/search"))
        assertTrue(CleartextGuard.isAllowedUrl("http://10.0.2.2:8000/manifest.json"))
        assertTrue(CleartextGuard.isAllowedUrl("http://10.1.2.3:8080/stream/1"))
        assertTrue(CleartextGuard.isAllowedUrl("http://172.16.5.9/stream/1"))
        assertTrue(CleartextGuard.isAllowedUrl("http://192.168.1.42:4533/manifest.json"))
        assertTrue(CleartextGuard.isAllowedUrl("http://nas.local:8080/manifest.json"))
        assertTrue(CleartextGuard.isAllowedUrl("http://media.home.arpa/manifest.json"))
    }

    @Test
    fun `respects allowLanCleartext false while still permitting loopback`() {
        assertTrue(CleartextGuard.isAllowedUrl("http://127.0.0.1:8080/manifest.json", allowLanCleartext = false))
        assertFalse(CleartextGuard.isAllowedUrl("http://192.168.1.42:8080/manifest.json", allowLanCleartext = false))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `requireAllowedUrl throws for remote cleartext`() {
        CleartextGuard.requireAllowedUrl("http://evil.example.org/stream/1")
    }

    @Test
    fun `rejects non-http schemes and empty urls`() {
        assertFalse(CleartextGuard.isAllowedUrl("ftp://example.com/file.flac"))
        assertFalse(CleartextGuard.isAllowedUrl("javascript:alert(1)"))
        assertFalse(CleartextGuard.isAllowedUrl(""))
        assertEquals("https://ok.example.com", CleartextGuard.requireAllowedUrl("  https://ok.example.com  "))
    }
}
