package io.github.aedev.flow.data.sources

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeSourcePersistence : SourcePersistence {
    var json: String? = null
    val secrets = mutableMapOf<String, String>()

    override fun readSourcesJson(): String? = json

    override fun writeSourcesJson(json: String) {
        this.json = json
    }

    override fun readSealedSecret(sourceId: String): String? = secrets[sourceId]

    override fun writeSealedSecret(
        sourceId: String,
        sealedValue: String,
    ) {
        secrets[sourceId] = sealedValue
    }

    override fun removeSealedSecret(sourceId: String) {
        secrets.remove(sourceId)
    }

    override fun seal(plain: String): String = "sealed:$plain"

    override fun open(stored: String?): String = stored?.removePrefix("sealed:").orEmpty()
}

class SourceRegistryTest {
    @Test
    fun `initializes built-ins with jiosaavn opt-in disabled and honest lossless flags`() {
        val registry = SourceRegistry(FakeSourcePersistence())
        val sources = registry.sources.value

        val yt = sources.first { it.id == SourceRegistry.ID_YOUTUBE_MUSIC }
        val saavn = sources.first { it.id == SourceRegistry.ID_JIOSAAVN }
        val local = sources.first { it.id == SourceRegistry.ID_LOCAL_FILES }

        assertTrue(yt.enabled)
        assertFalse(yt.supportsLossless)
        assertFalse(saavn.enabled)
        assertFalse(saavn.supportsLossless)
        assertTrue(local.enabled)
        assertTrue(local.supportsLossless)
    }

    @Test
    fun `adds addon with sealed auth header detects duplicates and removes cleanly`() {
        val store = FakeSourcePersistence()
        val registry = SourceRegistry(store)

        val added =
            registry.addAddon(
                rawUrl = "https://hifi.example.com/manifest.json",
                name = "My HiFi",
                authHeaderName = "Authorization",
                authHeaderValue = "Bearer topsecret",
            )
        assertTrue(added.isSuccess)
        val cfg = added.getOrThrow()

        // Secret is sealed in persistence and never written into the JSON list
        assertEquals("sealed:Bearer topsecret", store.secrets[cfg.id])
        assertFalse(store.json.orEmpty().contains("topsecret"))
        assertEquals("Bearer topsecret", registry.getAuthHeaderValue(cfg.id))
        assertTrue(registry.hasStoredAuthSecret(cfg.id))

        // Duplicate detection ignores /manifest.json suffix and trailing slashes
        assertNotNull(registry.duplicateOf("https://hifi.example.com/"))
        assertTrue(registry.addAddon("https://hifi.example.com").isFailure)

        // Built-ins cannot be removed
        assertFalse(registry.removeAddon(SourceRegistry.ID_YOUTUBE_MUSIC))

        // Removing addon wipes its stored secret
        assertTrue(registry.removeAddon(cfg.id))
        assertFalse(registry.hasStoredAuthSecret(cfg.id))
    }

    @Test
    fun `reorders priority and persists across reload`() {
        val store = FakeSourcePersistence()
        val registry = SourceRegistry(store)
        val a = registry.addAddon("https://a.example.com", name = "A").getOrThrow()
        val b = registry.addAddon("https://b.example.com", name = "B").getOrThrow()

        registry.moveUp(b.id)
        val reloaded = SourceRegistry(store)
        assertEquals(b.id, reloaded.sources.value[0].id)
        assertEquals(a.id, reloaded.sources.value[1].id)
    }

    @Test
    fun `source resolver prefers matching lossless candidate over lossy`() {
        val lossy = SourceSearchResult("s1", "S1", SourceKind.ADDON, "1", "Midnight City", "M83", "Hurry Up", 243, "", AudioQualityTier.HIGH_QUALITY)
        val flac = SourceSearchResult("s1", "S1", SourceKind.ADDON, "2", "Midnight City", "M83", "Hurry Up", 243, "", AudioQualityTier.LOSSLESS)
        val best = SourceResolver.pickBestMatch(listOf(lossy, flac), "Midnight City", "M83", 243)
        assertEquals("2", best?.trackId)
    }
}
