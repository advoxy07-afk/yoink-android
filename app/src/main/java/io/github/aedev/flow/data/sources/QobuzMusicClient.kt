/*
 * Direct Qobuz client using USER-AUTHORIZED credentials only (no embedded app secrets,
 * no bypassing paid subscriptions). Users supply their own Qobuz app_id, app_secret, and
 * user_auth_token from their account, stored AES-256-GCM sealed inside Android Keystore.
 *
 * Adapted from ReChord's QobuzClient (GPL-3.0 License).
 */
package io.github.aedev.flow.data.sources

import io.github.aedev.flow.network.CleartextGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class QobuzMusicClient(
    private val httpClient: OkHttpClient = defaultClient(),
) {
    /** Credentials are packed as `appSecret\nuserAuthToken` inside SourceRegistry's Keystore secret slot. */
    data class Credentials(
        val appId: String,
        val appSecret: String,
        val userAuthToken: String,
    ) {
        val isComplete: Boolean
            get() = appId.isNotBlank() && appSecret.isNotBlank() && userAuthToken.isNotBlank()
    }

    suspend fun search(
        config: SourceConfig,
        query: String,
        creds: Credentials,
        limit: Int = 20,
    ): Result<List<SourceSearchResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!creds.isComplete) throw IllegalStateException("Qobuz requires user-supplied App ID, App Secret, and User Auth Token.")
                val url =
                    "$API_BASE/track/search".toHttpUrl().newBuilder()
                        .addQueryParameter("query", query.trim())
                        .addQueryParameter("limit", limit.coerceIn(1, 50).toString())
                        .addQueryParameter("app_id", creds.appId)
                        .build()
                val req =
                    Request.Builder()
                        .url(url)
                        .get()
                        .header("X-App-Id", creds.appId)
                        .header("X-User-Auth-Token", creds.userAuthToken)
                        .header("Accept", "application/json")
                        .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Qobuz search failed: HTTP ${resp.code}")
                    val body = resp.body?.string() ?: throw IOException("Empty Qobuz response.")
                    parseSearchResults(config, body)
                }
            }
        }

    suspend fun resolveStream(
        config: SourceConfig,
        trackId: String,
        creds: Credentials,
    ): Result<ResolvedSourceStream> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!creds.isComplete) throw IllegalStateException("Qobuz credentials incomplete.")
                val formatId = qualityToFormatId(config.preferredQuality)
                val ts = (System.currentTimeMillis() / 1000L).toString()
                val sig = computeRequestSig(formatId = formatId, trackId = trackId.trim(), timestampSec = ts, appSecret = creds.appSecret)
                val url =
                    "$API_BASE/track/getFileUrl".toHttpUrl().newBuilder()
                        .addQueryParameter("track_id", trackId.trim())
                        .addQueryParameter("format_id", formatId.toString())
                        .addQueryParameter("intent", "stream")
                        .addQueryParameter("request_ts", ts)
                        .addQueryParameter("request_sig", sig)
                        .addQueryParameter("app_id", creds.appId)
                        .build()
                val req =
                    Request.Builder()
                        .url(url)
                        .get()
                        .header("X-App-Id", creds.appId)
                        .header("X-User-Auth-Token", creds.userAuthToken)
                        .header("Accept", "application/json")
                        .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Qobuz stream failed: HTTP ${resp.code}")
                    val body = resp.body?.string() ?: throw IOException("Empty Qobuz stream response.")
                    parseStreamResponse(config, body)
                }
            }
        }

    companion object {
        const val API_BASE = "https://www.qobuz.com/api.json/0.2"

        fun qualityToFormatId(quality: String): Int =
            when (quality.lowercase()) {
                "max", "hires_192", "24_192" -> 27
                "hires", "hires_96", "24_96" -> 7
                "lossless", "cd", "flac" -> 6
                else -> 5 // MP3 320 kbps
            }

        fun packSecret(
            appSecret: String,
            userAuthToken: String,
        ): String = "${appSecret.trim()}\n${userAuthToken.trim()}"

        fun unpackCredentials(
            appId: String,
            packedSecret: String,
        ): Credentials {
            val parts = packedSecret.split('\n', limit = 2)
            return Credentials(
                appId = appId.trim(),
                appSecret = parts.getOrElse(0) { "" }.trim(),
                userAuthToken = parts.getOrElse(1) { "" }.trim(),
            )
        }

        internal fun computeRequestSig(
            formatId: Int,
            trackId: String,
            timestampSec: String,
            appSecret: String,
        ): String {
            val payload = "trackgetFileUrlformat_id${formatId}intentstreamtrack_id${trackId}${timestampSec}${appSecret}"
            return MessageDigest.getInstance("MD5")
                .digest(payload.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }

        internal fun parseSearchResults(
            config: SourceConfig,
            rawJson: String,
        ): List<SourceSearchResult> {
            val root = Json { ignoreUnknownKeys = true; isLenient = true }.parseToJsonElement(rawJson).jsonObject
            val tracks = (root["tracks"] as? JsonObject)?.get("items") as? JsonArray ?: return emptyList()
            return tracks.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val performer = obj["performer"] as? JsonObject
                val album = obj["album"] as? JsonObject
                val images = album?.get("image") as? JsonObject
                val hiRes = obj["hires_streamable"]?.jsonPrimitive?.booleanOrNull == true
                val tier = if (hiRes) AudioQualityTier.HI_RES_LOSSLESS else AudioQualityTier.LOSSLESS
                SourceSearchResult(
                    sourceId = config.id,
                    sourceName = config.name.ifBlank { "Qobuz" },
                    sourceKind = SourceKind.QOBUZ,
                    trackId = id,
                    title = title,
                    artist = performer?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty(),
                    album = album?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty(),
                    durationSec = obj["duration"]?.jsonPrimitive?.intOrNull ?: 0,
                    artworkUrl = images?.get("large")?.jsonPrimitive?.contentOrNull.orEmpty(),
                    advertisedQuality = tier,
                )
            }
        }

        internal fun parseStreamResponse(
            config: SourceConfig,
            rawJson: String,
        ): ResolvedSourceStream {
            val obj = Json { ignoreUnknownKeys = true; isLenient = true }.parseToJsonElement(rawJson).jsonObject
            val url = obj["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: throw IOException("Qobuz did not return a playable URL (check subscription/credentials).")
            val safeUrl = CleartextGuard.requireAllowedUrl(url)
            val mime = obj["mime_type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val sampleRateKhz = obj["sampling_rate"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val sampleRateHz = (sampleRateKhz * 1000.0).toInt()
            val bitDepth = obj["bit_depth"]?.jsonPrimitive?.intOrNull ?: 0
            val formatId = obj["format_id"]?.jsonPrimitive?.intOrNull ?: 0
            val isLossless = mime.contains("flac", ignoreCase = true) || formatId >= 6
            val tier =
                when {
                    isLossless && (bitDepth > 16 || sampleRateHz > 48_000) -> AudioQualityTier.HI_RES_LOSSLESS
                    isLossless -> AudioQualityTier.LOSSLESS
                    else -> AudioQualityTier.HIGH_QUALITY
                }
            return ResolvedSourceStream(
                sourceId = config.id,
                sourceName = config.name.ifBlank { "Qobuz" },
                url = safeUrl,
                mimeType = mime.ifBlank { if (isLossless) "audio/flac" else "audio/mpeg" },
                codec = if (isLossless) "flac" else "mp3",
                container = if (isLossless) "flac" else "mp3",
                sampleRateHz = sampleRateHz,
                bitDepth = bitDepth,
                bitrateKbps = if (!isLossless) 320 else 0,
                qualityTier = tier,
                manifestType = "none",
                allowDownloads = false,
            )
        }

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .followSslRedirects(false)
                .build()
    }
}
