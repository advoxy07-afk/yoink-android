/*
 * Priority-ordered music source resolver unifying HTTP Addons, user-authorized Qobuz,
 * Jellyfin, WebDAV Music Libraries, opt-in JioSaavn, and Flow's YouTube Music fallback
 * behind one interface.
 *
 * Strictly preserves source honesty: never re-labels a lossy stream as lossless,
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
    private val jellyfinClient: JellyfinMusicClient = JellyfinMusicClient(),
    private val subsonicClient: SubsonicMusicClient = SubsonicMusicClient(),
    private val webDavClient: WebDavMusicClient = WebDavMusicClient(),
    private val qobuzClient: QobuzMusicClient = QobuzMusicClient(),
) {
    /** Tracks metadata for the most recently resolved non-YT stream so the quality UI stays honest. */
    private val _lastResolved = MutableStateFlow<ActiveSourceInfo?>(null)
    val lastResolved: StateFlow<ActiveSourceInfo?> = _lastResolved.asStateFlow()

    fun clearActiveSource() {
        _lastResolved.value = null
    }

    /** True if any non-YouTube external source is currently enabled (fast zero-I/O check). */
    fun hasEnabledExternalSources(): Boolean =
        registry.orderedEnabledSources.any {
            it.kind != SourceKind.YOUTUBE_MUSIC && it.kind != SourceKind.LOCAL_FILES
        }

    /**
     * Searches every enabled external source in priority order and returns combined hits.
     * YouTube Music search continues through Flow's native InnerTube repository.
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
                    addonClient.search(source, query, title, artist, secret).onSuccess(results::addAll)
                }
                SourceKind.QOBUZ -> {
                    val creds = QobuzMusicClient.unpackCredentials(source.appId, registry.getAuthHeaderValue(source.id))
                    if (creds.isComplete) {
                        qobuzClient.search(source, query, creds).onSuccess(results::addAll)
                    }
                }
                SourceKind.JELLYFIN -> {
                    val token = registry.getAuthHeaderValue(source.id)
                    if (token.isNotBlank()) {
                        jellyfinClient.search(source, query, token).onSuccess(results::addAll)
                    }
                }
                SourceKind.SUBSONIC -> {
                    val password = registry.getAuthHeaderValue(source.id)
                    if (source.username.isNotBlank() && password.isNotBlank()) {
                        subsonicClient.search(source, query, password).onSuccess(results::addAll)
                    }
                }
                SourceKind.WEBDAV -> {
                    val password = registry.getAuthHeaderValue(source.id)
                    webDavClient.indexAudioTracks(source, password, query = query, maxTracks = 50).onSuccess(results::addAll)
                }
                SourceKind.JIOSAAVN -> {
                    jioSaavnSource.search(source, query).onSuccess(results::addAll)
                }
                SourceKind.YOUTUBE_MUSIC, SourceKind.LOCAL_FILES -> Unit
            }
        }
        return results
    }

    /**
     * Attempts to resolve a higher-priority playable stream for [title]/[artist] from enabled
     * external sources ranked BEFORE YouTube Music. Returns null when none match (caller falls
     * back seamlessly to YouTube Music).
     */
    suspend fun resolveBestExternalStream(
        title: String,
        artist: String,
        expectedDurationSec: Int = 0,
    ): ResolvedSourceStream? {
        val query = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return null

        for (source in registry.orderedEnabledSources) {
            if (source.kind == SourceKind.YOUTUBE_MUSIC) {
                // Respect user's priority order: stop upgrading once YouTube Music is reached.
                return null
            }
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
                                httpHeaders =
                                    if (source.authHeaderName.isNotBlank() && secret.isNotBlank()) {
                                        mapOf(source.authHeaderName to secret)
                                    } else {
                                        emptyMap()
                                    },
                            )
                        } else {
                            addonClient.resolveStream(source, best.trackId, secret).getOrNull()
                        }
                    if (resolved != null) {
                        recordResolved(source, resolved)
                        return resolved
                    }
                }
                SourceKind.QOBUZ -> {
                    val creds = QobuzMusicClient.unpackCredentials(source.appId, registry.getAuthHeaderValue(source.id))
                    if (!creds.isComplete) continue
                    val hits = qobuzClient.search(source, query, creds, limit = 8).getOrNull().orEmpty()
                    val best = pickBestMatch(hits, title, artist, expectedDurationSec) ?: continue
                    val resolved = qobuzClient.resolveStream(source, best.trackId, creds).getOrNull()
                    if (resolved != null) {
                        recordResolved(source, resolved)
                        return resolved
                    }
                }
                SourceKind.JELLYFIN -> {
                    val token = registry.getAuthHeaderValue(source.id)
                    if (token.isBlank()) continue
                    val hits = jellyfinClient.search(source, query, token, limit = 8).getOrNull().orEmpty()
                    val best = pickBestMatch(hits, title, artist, expectedDurationSec) ?: continue
                    val resolved = jellyfinClient.resolveStream(source, best.trackId, token).getOrNull()
                    if (resolved != null) {
                        recordResolved(source, resolved)
                        return resolved
                    }
                }
                SourceKind.SUBSONIC -> {
                    val password = registry.getAuthHeaderValue(source.id)
                    if (source.username.isBlank() || password.isBlank()) continue
                    val hits = subsonicClient.search(source, query, password, limit = 8).getOrNull().orEmpty()
                    val best = pickBestMatch(hits, title, artist, expectedDurationSec) ?: continue
                    val resolved = subsonicClient.resolveStream(source, best.trackId, password).getOrNull()
                    if (resolved != null) {
                        recordResolved(source, resolved)
                        return resolved
                    }
                }
                SourceKind.WEBDAV -> {
                    val password = registry.getAuthHeaderValue(source.id)
                    val hits = webDavClient.indexAudioTracks(source, password, query = title, maxTracks = 15).getOrNull().orEmpty()
                    val best = pickBestMatch(hits, title, artist, expectedDurationSec) ?: continue
                    val resolved = webDavClient.resolveStream(source, best.trackId, password).getOrNull()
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
                SourceKind.LOCAL_FILES, SourceKind.YOUTUBE_MUSIC -> Unit
            }
        }
        return null
    }

    /** Resolves a direct `yoink-src:<sourceId>:<trackId>` media ID straight to a playable stream. */
    suspend fun resolveByMediaId(mediaId: String): Result<ResolvedSourceStream> {
        val (sourceId, trackId) =
            SourceMediaIds.decode(mediaId)
                ?: return Result.failure(IllegalArgumentException("Invalid external mediaId: $mediaId"))
        return resolveSpecificStream(sourceId, trackId)
    }

    suspend fun resolveSpecificStream(
        sourceId: String,
        trackId: String,
    ): Result<ResolvedSourceStream> {
        val source =
            registry.sources.value.firstOrNull { it.id == sourceId }
                ?: return Result.failure(IllegalArgumentException("Source $sourceId not found."))
        val secret = registry.getAuthHeaderValue(source.id)
        val result =
            when (source.kind) {
                SourceKind.ADDON ->
                    addonClient.resolveStream(source, trackId, secret).map { stream ->
                        if (source.authHeaderName.isNotBlank() && secret.isNotBlank() && stream.httpHeaders.isEmpty()) {
                            stream.copy(httpHeaders = mapOf(source.authHeaderName to secret))
                        } else {
                            stream
                        }
                    }
                SourceKind.QOBUZ -> {
                    val creds = QobuzMusicClient.unpackCredentials(source.appId, secret)
                    qobuzClient.resolveStream(source, trackId, creds)
                }
                SourceKind.JELLYFIN -> jellyfinClient.resolveStream(source, trackId, secret)
                SourceKind.SUBSONIC -> subsonicClient.resolveStream(source, trackId, secret)
                SourceKind.WEBDAV -> webDavClient.resolveStream(source, trackId, secret)
                SourceKind.JIOSAAVN -> jioSaavnSource.resolveStream(source, trackId)
                else -> Result.failure(UnsupportedOperationException("Source ${source.kind} uses native playback."))
            }
        result.onSuccess { recordResolved(source, it) }
        return result
    }

    /** Probes health / manifest version (supports HTTP Addons, Jellyfin, Subsonic, WebDAV, and Qobuz). */
    suspend fun probeAddon(sourceId: String): Result<String> {
        val source =
            registry.sources.value.firstOrNull { it.id == sourceId }
                ?: return Result.failure(IllegalArgumentException("Source $sourceId not found."))
        val secret = registry.getAuthHeaderValue(source.id)
        return when (source.kind) {
            SourceKind.ADDON -> {
                val res = addonClient.probeHealth(source, secret)
                res.onSuccess { manifest ->
                    val oldVer = source.version
                    val newVer = manifest.version.ifBlank { "1" }
                    val msg =
                        if (oldVer.isNotBlank() && oldVer != newVer) {
                            "Updated v$oldVer → v$newVer"
                        } else {
                            "Healthy · v$newVer"
                        }
                    registry.updateProbeResult(source.id, true, msg, manifest)
                }.onFailure { err ->
                    registry.updateProbeResult(source.id, false, err.message ?: "Connection failed")
                }.map { it.version.ifBlank { "1" } }
            }
            SourceKind.JELLYFIN -> {
                val res = jellyfinClient.probeHealth(source, secret)
                res.onSuccess { msg -> registry.updateProbeResult(source.id, true, msg) }
                    .onFailure { err -> registry.updateProbeResult(source.id, false, err.message ?: "Probe failed") }
                res
            }
            SourceKind.SUBSONIC -> {
                val res = subsonicClient.probeHealth(source, secret)
                res.onSuccess { msg -> registry.updateProbeResult(source.id, true, msg) }
                    .onFailure { err -> registry.updateProbeResult(source.id, false, err.message ?: "Subsonic probe failed") }
                res
            }
            SourceKind.WEBDAV -> {
                val res = webDavClient.probeHealth(source, secret)
                res.onSuccess { count -> registry.updateProbeResult(source.id, true, "Connected · $count root items") }
                    .onFailure { err -> registry.updateProbeResult(source.id, false, err.message ?: "PROPFIND failed") }
                res.map { "$it items" }
            }
            SourceKind.QOBUZ -> {
                val creds = QobuzMusicClient.unpackCredentials(source.appId, secret)
                val res = qobuzClient.search(source, "test", creds, limit = 1)
                res.onSuccess { registry.updateProbeResult(source.id, true, "Authenticated & reachable") }
                    .onFailure { err -> registry.updateProbeResult(source.id, false, err.message ?: "Auth check failed") }
                res.map { "OK" }
            }
            else -> Result.failure(UnsupportedOperationException("Built-in source does not require health probing."))
        }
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
