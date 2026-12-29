/*
 * Priority-ordered music source resolver unifying HTTP Addons, opt-in JioSaavn,
 * and Flow's YouTube Music fallback behind one interface.
 *
 * Strictly preserves upstream source honesty: never re-labels a lossy stream as lossless,
 * never bypasses DRM/encrypted streams, and enforces CleartextGuard on every remote URL.
 */
package io.github.aedev.flow.data.sources

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Snapshot of the external source that supplied the active track's stream (if any). */
data class ActiveSourceInfo(
    val sourceId: String,
    val sourceName: String,
    val sourceKind: SourceKind,
    val advertisedTier: AudioQualityTier,
    val codec: String,
    val container: String,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val bitrateKbps: Int,
)

class SourceResolver(
    private val registry: SourceRegistry,
    private val addonClient: AddonClient = AddonClient(),
    private val jioSaavnSource: JioSaavnSource = JioSaavnSource(),
) {
    /** Tracks metadata for the most recently resolved non-YT stream so the quality UI stays honest. */
    private val _lastResolved = MutableStateFlow<ActiveSourceInfo?>(null)
    val lastResolved: StateFlow<ActiveSourceInfo?> = _lastResolved.asStateFlow()

    fun clearActiveSource() {
        _lastResolved.value = null
    }

    /**
     * Searches every enabled external source (Addons & opt-in JioSaavn) in priority order
     * and returns grouped results. YouTube Music search continues through Flow's existing
     * InnerTube repository so nothing duplicates or slows down native YT Music browsing.
     */
    suspend fun searchExternalSources(
        query: String,
        title: String? = null,
        artist: String? = null,
    ): List<SourceSearchResult> {
        if (query.isBlank()) return emptyList()
        val results = mutableListOf<SourceSearchResult>()
        for (source in registry.orderedEnabledSources) {
            when (source.kind) {
                SourceKind.ADDON -> {
                    val secret = registry.getAuthHeaderValue(source.id)
                    addonClient.search(source, query, title, artist, secret).onSuccess { hits ->
                        results.addAll(hits)
                    }
                }
                SourceKind.JIOSAAVN -> {
                    jioSaavnSource.search(source, query).onSuccess { hits ->
                        results.addAll(hits)
                    }
                }
                SourceKind.YOUTUBE_MUSIC, SourceKind.LOCAL_FILES -> Unit
            }
        }
        return results
    }

    /**
     * Attempts to resolve a higher-priority playable stream for [title]/[artist] from enabled
     * Addons or opt-in JioSaavn. Returns null when no external source matches (caller falls back
     * seamlessly to YouTube Music).
     */
    suspend fun resolveBestExternalStream(
        title: String,
        artist: String,
        expectedDurationSec: Int = 0,
    ): ResolvedSourceStream? {
        val query = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return null

        for (source in registry.orderedEnabledSources) {
            when (source.kind) {
                SourceKind.ADDON -> {
                    val secret = registry.getAuthHeaderValue(source.id)
                    val hits = addonClient.search(source, query, title, artist, secret).getOrNull().orEmpty()
                    val best = pickBestMatch(hits, title, artist, expectedDurationSec) ?: continue
                    val direct = best.directStreamUrl
                    val resolved =
                        if (!direct.isNullOrBlank()) {
                            ResolvedSourceStream(
                                sourceId = source.id,
                                sourceName = source.name,
                                url = direct,
                                mimeType = null,
                                codec = "",
                                container = "",
                                sampleRateHz = 0,
                                bitDepth = 0,
                                bitrateKbps = 0,
                                qualityTier = best.advertisedQuality,
                                manifestType = "none",
                                allowDownloads = source.allowDownloads,
                            )
                        } else {
                            addonClient.resolveStream(source, best.trackId, secret).getOrNull()
                        }
                    if (resolved != null) {
                        recordResolved(source, resolved)
                        return resolved
                    }
                }
                SourceKind.JIOSAAVN -> {
                    val hits = jioSaavnSource.search(source, query, limit = 8).getOrNull().orEmpty()
                    val best = pickBestMatch(hits, title, artist, expectedDurationSec) ?: continue
                    val resolved = jioSaavnSource.resolveStream(source, best.trackId).getOrNull()
                    if (resolved != null) {
                        recordResolved(source, resolved)
                        return resolved
                    }
                }
                SourceKind.YOUTUBE_MUSIC, SourceKind.LOCAL_FILES -> Unit
            }
        }
        return null
    }

    suspend fun resolveSpecificStream(
        sourceId: String,
        trackId: String,
    ): Result<ResolvedSourceStream> {
        val source =
            registry.sources.value.firstOrNull { it.id == sourceId }
                ?: return Result.failure(IllegalArgumentException("Source $sourceId not found."))
        val result =
            when (source.kind) {
                SourceKind.ADDON -> addonClient.resolveStream(source, trackId, registry.getAuthHeaderValue(source.id))
                SourceKind.JIOSAAVN -> jioSaavnSource.resolveStream(source, trackId)
                else -> Result.failure(UnsupportedOperationException("Source ${source.kind} uses native playback."))
            }
        result.onSuccess { recordResolved(source, it) }
        return result
    }

    suspend fun probeAddon(
        sourceId: String,
    ): Result<AddonManifest> {
        val source =
            registry.sources.value.firstOrNull { it.id == sourceId }
                ?: return Result.failure(IllegalArgumentException("Source $sourceId not found."))
        if (source.kind != SourceKind.ADDON) {
            return Result.failure(UnsupportedOperationException("Only HTTP addons can be probed."))
        }
        val secret = registry.getAuthHeaderValue(source.id)
        val result = addonClient.probeHealth(source, secret)
        result
            .onSuccess { manifest ->
                registry.updateProbeResult(
                    sourceId = source.id,
                    ok = true,
                    message = "Healthy · v${manifest.version.ifBlank { "1" }}",
                    manifest = manifest,
                )
            }.onFailure { err ->
                registry.updateProbeResult(
                    sourceId = source.id,
                    ok = false,
                    message = err.message ?: "Connection failed",
                )
            }
        return result
    }

    private fun recordResolved(
        source: SourceConfig,
        stream: ResolvedSourceStream,
    ) {
        _lastResolved.value =
            ActiveSourceInfo(
                sourceId = source.id,
                sourceName = source.name,
                sourceKind = source.kind,
                advertisedTier = stream.qualityTier,
                codec = stream.codec,
                container = stream.container,
                sampleRateHz = stream.sampleRateHz,
                bitDepth = stream.bitDepth,
                bitrateKbps = stream.bitrateKbps,
            )
    }

    companion object {
        internal fun pickBestMatch(
            candidates: List<SourceSearchResult>,
            targetTitle: String,
            targetArtist: String,
            expectedDurationSec: Int,
        ): SourceSearchResult? {
            if (candidates.isEmpty()) return null
            val normTitle = normalize(targetTitle)
            val normArtist = normalize(targetArtist)
            return candidates
                .map { item ->
                    var score = 0
                    val t = normalize(item.title)
                    val a = normalize(item.artist)
                    if (t == normTitle) score += 10
                    else if (t.contains(normTitle) || normTitle.contains(t)) score += 6
                    if (normArtist.isNotBlank() && (a.contains(normArtist) || normArtist.contains(a))) score += 5
                    if (expectedDurationSec > 0 && item.durationSec > 0) {
                        val diff = kotlin.math.abs(item.durationSec - expectedDurationSec)
                        if (diff <= 3) score += 4 else if (diff <= 10) score += 2 else if (diff > 30) score -= 4
                    }
                    // Slight preference for honest lossless when title/artist match identically
                    if (item.advertisedQuality.isLossless) score += 1
                    item to score
                }.filter { it.second >= 6 }
                .maxByOrNull { it.second }
                ?.first
        }

        private fun normalize(s: String): String =
            s.lowercase()
                .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ")
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        @Volatile
        private var instance: SourceResolver? = null

        fun getInstance(context: Context): SourceResolver =
            instance ?: synchronized(this) {
                instance ?: SourceResolver(SourceRegistry.getInstance(context)).also { instance = it }
            }
    }
}
