/*
 * Subsonic / Navidrome / OpenSubsonic audio server client for Yoink.
 * Uses pure OkHttp + kotlinx.serialization + standard salted MD5 token auth
 * (`t = md5(password + salt)`, `s = salt`) so plaintext passwords are NEVER
 * sent over the network.
 *
 * Enforces CleartextGuard (HTTPS for public servers, HTTP allowed only on LAN/loopback).
 * Honest quality labeling: FLAC/ALAC/WAV/PCM/AIFF -> LOSSLESS (or HI_RES_LOSSLESS
 * when sampleRate > 48kHz or bitDepth > 16); MP3/AAC/OGG/OPUS -> HIGH_QUALITY/STANDARD.
 */
package io.github.aedev.flow.data.sources

import io.github.aedev.flow.network.CleartextGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

@Serializable
internal data class SubsonicEnvelope(
    @SerialName("subsonic-response") val response: SubsonicResponse = SubsonicResponse(),
)

@Serializable
internal data class SubsonicResponse(
    val status: String = "",
    val version: String = "",
    val type: String = "",
    val serverVersion: String = "",
    val error: SubsonicError? = null,
    val searchResult3: SubsonicSearchResult3? = null,
)

@Serializable
internal data class SubsonicError(
    val code: Int = 0,
    val message: String = "",
)

@Serializable
internal data class SubsonicSearchResult3(
    val song: List<SubsonicSong> = emptyList(),
)

@Serializable
internal data class SubsonicSong(
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val duration: Int = 0,
    val coverArt: String = "",
    val suffix: String = "",
    val contentType: String = "",
    val bitRate: Int = 0,
    val samplingRate: Int = 0,
    val bitDepth: Int = 0,
)

class SubsonicMusicClient(
    private val httpClient: OkHttpClient = defaultClient(),
) {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    suspend fun probeHealth(
        config: SourceConfig,
        password: String,
    ): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = CleartextGuard.requireAllowedUrl(config.baseUrl.trim().trimEnd('/'))
                val url = buildEndpointUrl(base, "ping", config.username, password)
                val req = Request.Builder().url(url).header("Accept", "application/json").build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Subsonic ping failed: HTTP ${resp.code}")
                    val body = resp.body?.string() ?: throw IOException("Empty Subsonic response.")
                    val env = json.decodeFromString(SubsonicEnvelope.serializer(), body).response
                    if (!env.status.equals("ok", ignoreCase = true)) {
                        throw IOException(env.error?.message?.ifBlank { "Subsonic auth failed." } ?: "Subsonic auth failed.")
                    }
                    val server = env.type.ifBlank { "Subsonic" }
                    val ver = env.serverVersion.ifBlank { env.version }.ifBlank { "ok" }
                    "Connected · $server $ver"
                }
            }
        }

    suspend fun search(
        config: SourceConfig,
        query: String,
        password: String,
        limit: Int = 20,
    ): Result<List<SourceSearchResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = CleartextGuard.requireAllowedUrl(config.baseUrl.trim().trimEnd('/'))
                val url =
                    buildEndpointUrl(
                        baseUrl = base,
                        endpoint = "search3",
                        username = config.username,
                        password = password,
                        extraParams =
                            mapOf(
                                "query" to query,
                                "artistCount" to "0",
                                "albumCount" to "0",
                                "songCount" to limit.coerceIn(1, 50).toString(),
                            ),
                    )
                val req = Request.Builder().url(url).header("Accept", "application/json").build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Subsonic search failed: HTTP ${resp.code}")
                    val body = resp.body?.string() ?: throw IOException("Empty Subsonic response.")
                    val env = json.decodeFromString(SubsonicEnvelope.serializer(), body).response
                    if (!env.status.equals("ok", ignoreCase = true)) {
                        throw IOException(env.error?.message?.ifBlank { "Subsonic search error." } ?: "Subsonic search error.")
                    }
                    env.searchResult3?.song.orEmpty().mapNotNull { song ->
                        if (song.id.isBlank() || song.title.isBlank()) return@mapNotNull null
                        val art =
                            song.coverArt.takeIf { it.isNotBlank() }?.let { artId ->
                                buildEndpointUrl(
                                    baseUrl = base,
                                    endpoint = "getCoverArt",
                                    username = config.username,
                                    password = password,
                                    extraParams = mapOf("id" to artId, "size" to "512"),
                                )
                            }.orEmpty()
                        SourceSearchResult(
                            sourceId = config.id,
                            sourceName = config.name,
                            sourceKind = SourceKind.SUBSONIC,
                            trackId = song.id,
                            title = song.title,
                            artist = song.artist,
                            album = song.album,
                            durationSec = song.duration,
                            artworkUrl = art,
                            advertisedQuality = classifyQuality(song.suffix, song.samplingRate, song.bitDepth, song.bitRate),
                        )
                    }
                }
            }
        }

    fun resolveStream(
        config: SourceConfig,
        trackId: String,
        password: String,
    ): Result<ResolvedSourceStream> =
        runCatching {
            val base = CleartextGuard.requireAllowedUrl(config.baseUrl.trim().trimEnd('/'))
            val streamUrl =
                buildEndpointUrl(
                    baseUrl = base,
                    endpoint = "stream",
                    username = config.username,
                    password = password,
                    extraParams = mapOf("id" to trackId, "format" to "raw"),
                )
            ResolvedSourceStream(
                sourceId = config.id,
                sourceName = config.name,
                url = streamUrl,
                mimeType = null,
                codec = "",
                container = "",
                sampleRateHz = 0,
                bitDepth = 0,
                bitrateKbps = 0,
                qualityTier = AudioQualityTier.UNKNOWN,
                manifestType = "none",
                allowDownloads = config.allowDownloads,
            )
        }

    companion object {
        const val API_VERSION = "1.16.1"
        const val CLIENT_NAME = "Yoink"

        private val LOSSLESS_SUFFIXES = setOf("flac", "alac", "wav", "pcm", "aiff", "aif", "wv", "ape")

        /** Computes Subsonic token auth: `md5(password + salt)` as lowercase hex. */
        fun computeAuthToken(
            password: String,
            salt: String,
        ): String {
            val digest = MessageDigest.getInstance("MD5").digest((password + salt).toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun generateSalt(): String {
            val bytes = ByteArray(8)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        /**
         * Builds a Subsonic REST URL using salted MD5 token auth (never embeds plaintext password).
         */
        fun buildEndpointUrl(
            baseUrl: String,
            endpoint: String,
            username: String,
            password: String,
            extraParams: Map<String, String> = emptyMap(),
            salt: String = generateSalt(),
        ): String {
            val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
            val token = computeAuthToken(password, salt)
            val params =
                buildList {
                    add("u=${enc(username.trim())}")
                    add("t=$token")
                    add("s=${enc(salt)}")
                    add("v=$API_VERSION")
                    add("c=$CLIENT_NAME")
                    add("f=json")
                    extraParams.forEach { (k, v) -> add("${enc(k)}=${enc(v)}") }
                }.joinToString("&")
            return "${baseUrl.trimEnd('/')}/rest/$endpoint.view?$params"
        }

        /** Honest quality classification derived from actual server metadata. */
        fun classifyQuality(
            suffix: String,
            sampleRateHz: Int,
            bitDepth: Int,
            bitRateKbps: Int,
        ): AudioQualityTier {
            val ext = suffix.lowercase().trimStart('.')
            return when {
                ext in LOSSLESS_SUFFIXES && (sampleRateHz > 48_000 || bitDepth > 16) -> AudioQualityTier.HI_RES_LOSSLESS
                ext in LOSSLESS_SUFFIXES -> AudioQualityTier.LOSSLESS
                bitRateKbps >= 256 -> AudioQualityTier.HIGH_QUALITY
                bitRateKbps > 0 -> AudioQualityTier.STANDARD
                else -> AudioQualityTier.UNKNOWN
            }
        }

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
    }
}
