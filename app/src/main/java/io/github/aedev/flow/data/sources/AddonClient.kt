/*
 * HTTP JSON Addon client compatible with BitChord and ReChord's 3-endpoint addon protocol:
 *   GET /manifest.json
 *   GET /search?q=...&title=...&artist=...&quality=...
 *   GET /stream/{id}
 * Enforces CleartextGuard (HTTPS for public remote hosts) and refuses encrypted/DRM streams.
 * Adapted from BitChord / ReChord AddonClient.kt — GPL-3.0 License.
 */
package io.github.aedev.flow.data.sources

import io.github.aedev.flow.network.CleartextGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class AddonClient(
    private val httpClient: OkHttpClient = defaultClient(),
) {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    suspend fun fetchManifest(
        baseUrl: String,
        authHeaderName: String = "",
        authHeaderValue: String = "",
    ): Result<AddonManifest> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeBase = CleartextGuard.requireAllowedUrl(AddonUrlCodec.normalizeBaseUrl(baseUrl))
                val body = executeGet("$safeBase/manifest.json", authHeaderName, authHeaderValue)
                val manifest = json.decodeFromString(AddonManifest.serializer(), body)
                if (!manifest.isPlayable) {
                    throw IOException("Addon manifest is missing a valid id or search resource.")
                }
                manifest
            }
        }

    suspend fun probeHealth(
        config: SourceConfig,
        authHeaderValue: String = "",
    ): Result<AddonManifest> {
        val manifestResult = fetchManifest(config.baseUrl, config.authHeaderName, authHeaderValue)
        if (manifestResult.isSuccess) return manifestResult
        // Fallback probe mirroring BitChord/ReChord: check /search?q=test when manifest is absent
        return withContext(Dispatchers.IO) {
            runCatching {
                val safeBase = CleartextGuard.requireAllowedUrl(AddonUrlCodec.normalizeBaseUrl(config.baseUrl))
                val url =
                    "$safeBase/search".toHttpUrlOrNull()?.newBuilder()?.addQueryParameter("q", "test")?.build()?.toString()
                        ?: throw IOException("Invalid addon base URL.")
                val body = executeGet(url, config.authHeaderName, authHeaderValue)
                json.decodeFromString(AddonSearchResponse.serializer(), body)
                AddonManifest(
                    id = config.id,
                    name = config.name.ifBlank { safeBase },
                    resources = listOf("search"),
                )
            }
        }
    }

    suspend fun search(
        config: SourceConfig,
        query: String,
        title: String? = null,
        artist: String? = null,
        authHeaderValue: String = "",
    ): Result<List<SourceSearchResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeBase = CleartextGuard.requireAllowedUrl(AddonUrlCodec.normalizeBaseUrl(config.baseUrl))
                val urlBuilder =
                    "$safeBase/search".toHttpUrlOrNull()?.newBuilder()
                        ?: throw IOException("Invalid addon URL: $safeBase")
                urlBuilder.addQueryParameter("q", query)
                if (!title.isNullOrBlank()) urlBuilder.addQueryParameter("title", title)
                if (!artist.isNullOrBlank()) urlBuilder.addQueryParameter("artist", artist)
                if (config.preferredQuality.isNotBlank()) urlBuilder.addQueryParameter("quality", config.preferredQuality)

                val body = executeGet(urlBuilder.build().toString(), config.authHeaderName, authHeaderValue)
                val parsed = json.decodeFromString(AddonSearchResponse.serializer(), body)
                parsed.tracks
                    .filter { it.id.isNotBlank() && it.title.isNotBlank() }
                    .map { t ->
                        SourceSearchResult(
                            sourceId = config.id,
                            sourceName = config.name,
                            sourceKind = SourceKind.ADDON,
                            trackId = t.id,
                            title = t.title,
                            artist = t.artist,
                            album = t.album,
                            durationSec = t.duration.coerceAtLeast(0),
                            artworkUrl = t.artworkURL.ifBlank { t.albumArtworkURL },
                            advertisedQuality = classifyAdvertisedQuality(t.audioQuality, t.format, t.atmos),
                            directStreamUrl = t.streamURL.takeIf { it.isNotBlank() && CleartextGuard.isAllowedUrl(it) },
                        )
                    }
            }
        }

    suspend fun resolveStream(
        config: SourceConfig,
        trackId: String,
        authHeaderValue: String = "",
    ): Result<ResolvedSourceStream> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeBase = CleartextGuard.requireAllowedUrl(AddonUrlCodec.normalizeBaseUrl(config.baseUrl))
                val url =
                    "$safeBase/stream/".toHttpUrlOrNull()?.newBuilder()?.addPathSegment(trackId)?.build()?.toString()
                        ?: throw IOException("Invalid addon stream URL.")
                val body = executeGet(url, config.authHeaderName, authHeaderValue)
                val stream = json.decodeFromString(AddonStream.serializer(), body)
                parseAddonStream(config, stream)
            }
        }

    private fun executeGet(
        url: String,
        authHeaderName: String,
        authHeaderValue: String,
    ): String {
        CleartextGuard.requireAllowedUrl(url)
        val reqBuilder = Request.Builder().url(url).get().header("Accept", "application/json")
        if (authHeaderName.isNotBlank() && authHeaderValue.isNotBlank()) {
            reqBuilder.header(authHeaderName.trim(), authHeaderValue.trim())
        }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Addon returned HTTP ${resp.code}")
            }
            val body = resp.body?.string() ?: throw IOException("Empty response from addon.")
            if (body.length > MAX_JSON_BYTES) {
                throw IOException("Addon response exceeded maximum allowed size.")
            }
            return body
        }
    }

    companion object {
        private const val MAX_JSON_BYTES = 4 * 1024 * 1024

        fun parseAddonStream(
            config: SourceConfig,
            stream: AddonStream,
        ): ResolvedSourceStream {
            if (stream.error.isNotBlank()) {
                throw IOException("Addon stream error: ${stream.error}")
            }
            if (stream.encrypted) {
                throw SecurityException("Encrypted/DRM streams are refused by Yoink.")
            }
            val safeUrl = CleartextGuard.requireAllowedUrl(stream.url)
            val tier = classifyStreamQuality(stream)
            return ResolvedSourceStream(
                sourceId = config.id,
                sourceName = config.name,
                url = safeUrl,
                mimeType = stream.mimeType.ifBlank { stream.mediaType }.ifBlank { null },
                codec = stream.effectiveCodec,
                container = stream.container.ifBlank { stream.containerFormat }.lowercase(),
                sampleRateHz = stream.sampleRate.coerceAtLeast(0),
                bitDepth = stream.bitDepth.coerceAtLeast(0),
                bitrateKbps = stream.bitrate.coerceAtLeast(0),
                qualityTier = tier,
                manifestType = stream.manifest.lowercase().ifBlank { "none" },
                allowDownloads = config.allowDownloads,
            )
        }

        fun classifyAdvertisedQuality(
            rawQuality: String,
            format: String,
            atmos: Boolean,
        ): AudioQualityTier {
            if (atmos || rawQuality.contains("atmos", ignoreCase = true)) return AudioQualityTier.DOLBY_ATMOS
            val q = rawQuality.uppercase()
            val f = format.lowercase()
            return when {
                q.contains("HI_RES") || q.contains("HIRES") || q.contains("24BIT") -> AudioQualityTier.HI_RES_LOSSLESS
                q.contains("LOSSLESS") || f in setOf("flac", "alac", "wav", "aiff") -> AudioQualityTier.LOSSLESS
                q.contains("HIGH") || q.contains("320") || q.contains("256") -> AudioQualityTier.HIGH_QUALITY
                q.isNotBlank() || f.isNotBlank() -> AudioQualityTier.STANDARD
                else -> AudioQualityTier.UNKNOWN
            }
        }

        fun classifyStreamQuality(stream: AddonStream): AudioQualityTier {
            val q = stream.effectiveQualityLabel.uppercase()
            val mode = stream.audioMode.uppercase()
            if (q.contains("ATMOS") || mode.contains("ATMOS")) return AudioQualityTier.DOLBY_ATMOS
            if (stream.isLosslessContainerOrCodec) {
                return if (stream.bitDepth > 16 || stream.sampleRate > 48_000) {
                    AudioQualityTier.HI_RES_LOSSLESS
                } else {
                    AudioQualityTier.LOSSLESS
                }
            }
            if (stream.bitrate >= 256 || q.contains("HIGH") || q.contains("320")) return AudioQualityTier.HIGH_QUALITY
            if (stream.bitrate > 0 || q.isNotBlank()) return AudioQualityTier.STANDARD
            return AudioQualityTier.UNKNOWN
        }

        private fun defaultClient(): OkHttpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .followSslRedirects(false)
                .build()
    }
}
