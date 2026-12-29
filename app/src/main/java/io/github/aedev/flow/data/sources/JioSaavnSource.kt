/*
 * Opt-in JioSaavn music source adapter (AAC/MP4 up to 320 kbps — ALWAYS lossy, never lossless).
 *
 * Uses JioSaavn's public HTTPS JSON API endpoint for search & stream metadata resolution.
 * Disabled by default; users opt in explicitly from Settings → Music Sources.
 * Streams are classified strictly as STANDARD or HIGH_QUALITY (lossy).
 */
package io.github.aedev.flow.data.sources

import io.github.aedev.flow.network.CleartextGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class JioSaavnSource(
    private val httpClient: OkHttpClient = defaultClient(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun search(
        config: SourceConfig,
        query: String,
        limit: Int = 15,
    ): Result<List<SourceSearchResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!config.enabled || query.isBlank()) return@runCatching emptyList()
                val url =
                    API_BASE.toHttpUrl().newBuilder()
                        .addQueryParameter("__call", "search.getResults")
                        .addQueryParameter("_format", "json")
                        .addQueryParameter("_marker", "0")
                        .addQueryParameter("api_version", "4")
                        .addQueryParameter("ctx", "web6dot0")
                        .addQueryParameter("p", "1")
                        .addQueryParameter("n", limit.coerceIn(1, 30).toString())
                        .addQueryParameter("q", query.trim())
                        .build()
                val body = executeGet(url.toString())
                parseSearchResults(config, body)
            }
        }

    suspend fun resolveStream(
        config: SourceConfig,
        trackId: String,
    ): Result<ResolvedSourceStream> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!config.enabled) throw IllegalStateException("JioSaavn source is disabled.")
                val url =
                    API_BASE.toHttpUrl().newBuilder()
                        .addQueryParameter("__call", "song.getDetails")
                        .addQueryParameter("_format", "json")
                        .addQueryParameter("_marker", "0")
                        .addQueryParameter("api_version", "4")
                        .addQueryParameter("ctx", "web6dot0")
                        .addQueryParameter("pids", trackId.trim())
                        .build()
                val body = executeGet(url.toString())
                parseStreamResponse(config, trackId.trim(), body)
            }
        }

    private fun executeGet(url: String): String {
        CleartextGuard.requireAllowedUrl(url)
        val req =
            Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json")
                .header("User-Agent", "Mozilla/5.0 (Android) Yoink")
                .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("JioSaavn returned HTTP ${resp.code}")
            return resp.body?.string() ?: throw IOException("Empty response from JioSaavn.")
        }
    }

    companion object {
        const val API_BASE = "https://www.jiosaavn.com/api.php"

        internal fun parseSearchResults(
            config: SourceConfig,
            rawJson: String,
        ): List<SourceSearchResult> {
            val root = Json { ignoreUnknownKeys = true; isLenient = true }.parseToJsonElement(rawJson).jsonObject
            val results = root["results"] as? JsonArray ?: return emptyList()
            val desiredBitrate = config.preferredQuality.toIntOrNull() ?: 320
            val advertisedTier = if (desiredBitrate >= 256) AudioQualityTier.HIGH_QUALITY else AudioQualityTier.STANDARD
            return results.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = decodeHtmlEntities(obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty())
                if (title.isBlank()) return@mapNotNull null
                val more = obj["more_info"] as? JsonObject
                val artist = decodeHtmlEntities(
                    obj["subtitle"]?.jsonPrimitive?.contentOrNull
                        ?: more?.get("music")?.jsonPrimitive?.contentOrNull.orEmpty(),
                )
                val album = decodeHtmlEntities(more?.get("album")?.jsonPrimitive?.contentOrNull.orEmpty())
                val duration = more?.get("duration")?.jsonPrimitive?.intOrNull ?: 0
                val artwork = upgradeArtwork(obj["image"]?.jsonPrimitive?.contentOrNull.orEmpty())
                SourceSearchResult(
                    sourceId = config.id,
                    sourceName = "JioSaavn",
                    sourceKind = SourceKind.JIOSAAVN,
                    trackId = id,
                    title = title,
                    artist = artist,
                    album = album,
                    durationSec = duration.coerceAtLeast(0),
                    artworkUrl = artwork,
                    // Strictly lossy — JioSaavn never serves FLAC/ALAC lossless streams.
                    advertisedQuality = advertisedTier,
                )
            }
        }

        internal fun parseStreamResponse(
            config: SourceConfig,
            trackId: String,
            rawJson: String,
        ): ResolvedSourceStream {
            val root = Json { ignoreUnknownKeys = true; isLenient = true }.parseToJsonElement(rawJson).jsonObject
            val songs = root["songs"] as? JsonArray
            val songObj =
                songs?.firstOrNull() as? JsonObject
                    ?: (root[trackId] as? JsonObject)
                    ?: throw IOException("Track $trackId not found on JioSaavn.")
            val more = songObj["more_info"] as? JsonObject ?: songObj
            val rawMediaUrl = more["media_preview_url"]?.jsonPrimitive?.contentOrNull
                ?: more["vlink"]?.jsonPrimitive?.contentOrNull
                ?: throw IOException("No direct playable preview/stream URL provided by JioSaavn.")
            val normalizedUrl = upgradePreviewUrl(rawMediaUrl, config.preferredQuality)
            val safeUrl = CleartextGuard.requireAllowedUrl(normalizedUrl)
            val bitrate = parseBitrateFromUrl(safeUrl, config.preferredQuality)
            return ResolvedSourceStream(
                sourceId = config.id,
                sourceName = "JioSaavn",
                url = safeUrl,
                mimeType = "audio/mp4",
                codec = "aac",
                container = "mp4",
                sampleRateHz = 44_100,
                bitDepth = 0,
                bitrateKbps = bitrate,
                // Always lossy; never claim lossless for JioSaavn AAC streams.
                qualityTier = if (bitrate >= 256) AudioQualityTier.HIGH_QUALITY else AudioQualityTier.STANDARD,
                manifestType = "none",
                allowDownloads = false,
            )
        }

        private fun upgradePreviewUrl(
            raw: String,
            preferredQuality: String,
        ): String {
            val trimmed = raw.trim().replace("http://", "https://")
            val targetSuffix =
                when (preferredQuality) {
                    "96", "low" -> "_96.mp4"
                    "160", "medium" -> "_160.mp4"
                    else -> "_320.mp4"
                }
            return trimmed
                .replace("_96_p.mp4", targetSuffix)
                .replace("_160_p.mp4", targetSuffix)
                .replace("_320_p.mp4", targetSuffix)
        }

        private fun parseBitrateFromUrl(
            url: String,
            fallbackQuality: String,
        ): Int =
            when {
                url.contains("_320") -> 320
                url.contains("_160") -> 160
                url.contains("_96") -> 96
                else -> fallbackQuality.toIntOrNull()?.coerceIn(64, 320) ?: 160
            }

        private fun upgradeArtwork(raw: String): String =
            raw.trim()
                .replace("http://", "https://")
                .replace("150x150", "500x500")
                .replace("50x50", "500x500")

        internal fun decodeHtmlEntities(input: String): String =
            input
                .replace("&quot;", "\"")
                .replace("&#039;", "'")
                .replace("&apos;", "'")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .trim()

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .followSslRedirects(false)
                .build()
    }
}
