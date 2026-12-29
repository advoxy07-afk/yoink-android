/*
 * Jellyfin Audio library client for Yoink (pure OkHttp + kotlinx.serialization).
 * Supports user sign-in (/Users/AuthenticateByName), audio library health probe,
 * search (/Users/{userId}/Items?IncludeItemTypes=Audio), and direct lossless static streaming
 * (/Audio/{itemId}/stream?static=true).
 *
 * Enforces CleartextGuard (HTTPS for public servers, HTTP allowed only on LAN/loopback).
 * Adapted from ReChord's JellyfinClient (GPL-3.0 License).
 */
package io.github.aedev.flow.data.sources

import io.github.aedev.flow.network.CleartextGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

@Serializable
data class JellyfinAuthResult(
    @SerialName("AccessToken") val accessToken: String = "",
    @SerialName("User") val user: JellyfinUser = JellyfinUser(),
)

@Serializable
data class JellyfinUser(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String = "",
)

@Serializable
internal data class JellyfinItemsResponse(
    @SerialName("Items") val items: List<JellyfinAudioItem> = emptyList(),
)

@Serializable
internal data class JellyfinAudioItem(
    @SerialName("Id") val id: String = "",
    @SerialName("Name") val name: String = "",
    @SerialName("Artists") val artists: List<String> = emptyList(),
    @SerialName("AlbumArtist") val albumArtist: String = "",
    @SerialName("Album") val album: String = "",
    @SerialName("RunTimeTicks") val runTimeTicks: Long = 0L,
    @SerialName("Container") val container: String = "",
    @SerialName("MediaSources") val mediaSources: List<JellyfinMediaSource> = emptyList(),
)

@Serializable
internal data class JellyfinMediaSource(
    @SerialName("Container") val container: String = "",
    @SerialName("Bitrate") val bitrate: Int = 0,
    @SerialName("MediaStreams") val mediaStreams: List<JellyfinMediaStream> = emptyList(),
)

@Serializable
internal data class JellyfinMediaStream(
    @SerialName("Type") val type: String = "",
    @SerialName("Codec") val codec: String = "",
    @SerialName("SampleRate") val sampleRate: Int = 0,
    @SerialName("BitDepth") val bitDepth: Int = 0,
    @SerialName("BitRate") val bitRate: Int = 0,
)

class JellyfinMusicClient(
    private val httpClient: OkHttpClient = defaultClient(),
) {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    suspend fun signIn(
        serverUrl: String,
        username: String,
        password: String,
    ): Result<JellyfinAuthResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = CleartextGuard.requireAllowedUrl(serverUrl.trim().trimEnd('/'))
                val payload = """{"Username":${escapeJson(username.trim())},"Pw":${escapeJson(password)}}"""
                val req =
                    Request.Builder()
                        .url("$base/Users/AuthenticateByName")
                        .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                        .header("X-Emby-Authorization", CLIENT_HEADER)
                        .header("Accept", "application/json")
                        .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Jellyfin sign-in failed: HTTP ${resp.code}")
                    val body = resp.body?.string() ?: throw IOException("Empty Jellyfin response.")
                    val auth = json.decodeFromString(JellyfinAuthResult.serializer(), body)
                    if (auth.accessToken.isBlank() || auth.user.id.isBlank()) {
                        throw IOException("Jellyfin returned an incomplete authentication session.")
                    }
                    auth
                }
            }
        }

    suspend fun probeHealth(
        config: SourceConfig,
        accessToken: String,
    ): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = CleartextGuard.requireAllowedUrl(config.baseUrl.trim().trimEnd('/'))
                val userId = URLEncoder.encode(config.userId, "UTF-8")
                val req =
                    Request.Builder()
                        .url("$base/Users/$userId/Items?IncludeItemTypes=Audio&Recursive=true&Limit=1")
                        .get()
                        .header("X-Emby-Token", accessToken)
                        .header("Accept", "application/json")
                        .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Jellyfin probe failed: HTTP ${resp.code}")
                    "Connected"
                }
            }
        }

    suspend fun search(
        config: SourceConfig,
        query: String,
        accessToken: String,
        limit: Int = 25,
    ): Result<List<SourceSearchResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = CleartextGuard.requireAllowedUrl(config.baseUrl.trim().trimEnd('/'))
                val userId = URLEncoder.encode(config.userId, "UTF-8")
                val url =
                    "$base/Users/$userId/Items".toHttpUrlOrNull()?.newBuilder()
                        ?.addQueryParameter("IncludeItemTypes", "Audio")
                        ?.addQueryParameter("Recursive", "true")
                        ?.addQueryParameter("Fields", "MediaSources")
                        ?.addQueryParameter("Limit", limit.coerceIn(1, 50).toString())
                        ?.apply { if (query.isNotBlank()) addQueryParameter("SearchTerm", query.trim()) }
                        ?.build()
                        ?.toString()
                        ?: throw IOException("Invalid Jellyfin server URL.")
                val req =
                    Request.Builder()
                        .url(url)
                        .get()
                        .header("X-Emby-Token", accessToken)
                        .header("Accept", "application/json")
                        .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Jellyfin search failed: HTTP ${resp.code}")
                    val body = resp.body?.string() ?: throw IOException("Empty Jellyfin response.")
                    parseSearchResults(config, base, body)
                }
            }
        }

    fun resolveStream(
        config: SourceConfig,
        itemId: String,
        accessToken: String,
    ): Result<ResolvedSourceStream> =
        runCatching {
            val base = CleartextGuard.requireAllowedUrl(config.baseUrl.trim().trimEnd('/'))
            val safeId = URLEncoder.encode(itemId.trim(), "UTF-8")
            val streamUrl = "$base/Audio/$safeId/stream?static=true"
            CleartextGuard.requireAllowedUrl(streamUrl)
            ResolvedSourceStream(
                sourceId = config.id,
                sourceName = config.name.ifBlank { "Jellyfin" },
                url = streamUrl,
                mimeType = null,
                codec = "",
                container = "",
                sampleRateHz = 0,
                bitDepth = 0,
                bitrateKbps = 0,
                qualityTier = AudioQualityTier.UNKNOWN,
                manifestType = "none",
                allowDownloads = true,
                httpHeaders = if (accessToken.isNotBlank()) mapOf("X-Emby-Token" to accessToken) else emptyMap(),
            )
        }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val CLIENT_HEADER =
            "MediaBrowser Client=\"Yoink\", Device=\"Android\", DeviceId=\"yoink-android\", Version=\"3.3.0\""
        private val LOSSLESS_CODECS = setOf("flac", "alac", "wav", "pcm", "aiff", "dsd", "dsf", "dff", "wv", "ape")

        internal fun parseSearchResults(
            config: SourceConfig,
            baseUrl: String,
            rawJson: String,
        ): List<SourceSearchResult> {
            val parsed = Json { ignoreUnknownKeys = true; isLenient = true }.decodeFromString(JellyfinItemsResponse.serializer(), rawJson)
            return parsed.items.filter { it.id.isNotBlank() && it.name.isNotBlank() }.map { item ->
                val audioStream = item.mediaSources.firstOrNull()?.mediaStreams?.firstOrNull { it.type.equals("Audio", ignoreCase = true) }
                val codec = audioStream?.codec.orEmpty().ifBlank { item.container }.lowercase()
                val isLossless = codec in LOSSLESS_CODECS
                val hiRes = isLossless && ((audioStream?.bitDepth ?: 0) > 16 || (audioStream?.sampleRate ?: 0) > 48_000)
                val tier =
                    when {
                        hiRes -> AudioQualityTier.HI_RES_LOSSLESS
                        isLossless -> AudioQualityTier.LOSSLESS
                        (audioStream?.bitRate ?: 0) >= 256_000 -> AudioQualityTier.HIGH_QUALITY
                        codec.isNotBlank() -> AudioQualityTier.STANDARD
                        else -> AudioQualityTier.UNKNOWN
                    }
                SourceSearchResult(
                    sourceId = config.id,
                    sourceName = config.name.ifBlank { "Jellyfin" },
                    sourceKind = SourceKind.JELLYFIN,
                    trackId = item.id,
                    title = item.name,
                    artist = item.artists.joinToString(", ").ifBlank { item.albumArtist },
                    album = item.album,
                    durationSec = (item.runTimeTicks / 10_000_000L).toInt().coerceAtLeast(0),
                    artworkUrl = "$baseUrl/Items/${URLEncoder.encode(item.id, "UTF-8")}/Images/Primary",
                    advertisedQuality = tier,
                )
            }
        }

        private fun escapeJson(value: String): String =
            buildString {
                append('"')
                value.forEach { ch ->
                    when (ch) {
                        '\\' -> append("\\\\")
                        '"' -> append("\\\"")
                        '\n' -> append("\\n")
                        '\r' -> append("\\r")
                        '\t' -> append("\\t")
                        else -> append(ch)
                    }
                }
                append('"')
            }

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .followSslRedirects(false)
                .build()
    }
}
