/*
 * WebDAV Music Library client for Yoink (pure OkHttp + JDK XML parser, zero new deps).
 * Uses Depth-1 PROPFIND with strict XXE hardening, HTTP Basic Auth (stored sealed in
 * Android Keystore), and CleartextGuard (HTTPS required for public hosts; HTTP on LAN).
 *
 * Adapted from ReChord's WebDavClient (GPL-3.0 License).
 */
package io.github.aedev.flow.data.sources

import io.github.aedev.flow.network.CleartextGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.TimeUnit
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

data class WebDavAudioEntry(
    val path: String,
    val url: String,
    val fileName: String,
    val isDirectory: Boolean,
    val contentLength: Long,
    val contentType: String,
)

class WebDavMusicClient(
    private val httpClient: OkHttpClient = defaultClient(),
) {
    suspend fun probeHealth(
        config: SourceConfig,
        password: String,
    ): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val entries = listDirectory(config.baseUrl, config.username, password)
                entries.size
            }
        }

    suspend fun indexAudioTracks(
        config: SourceConfig,
        password: String,
        query: String = "",
        maxDepth: Int = 2,
        maxTracks: Int = 200,
    ): Result<List<SourceSearchResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rootUrl = CleartextGuard.requireAllowedUrl(config.baseUrl.trim().trimEnd('/'))
                val visited = mutableSetOf<String>()
                val queue = ArrayDeque<Pair<String, Int>>()
                queue.add(rootUrl to 0)
                val tracks = mutableListOf<SourceSearchResult>()
                val needle = query.trim().lowercase()

                while (queue.isNotEmpty() && tracks.size < maxTracks) {
                    val (dirUrl, depth) = queue.removeFirst()
                    if (!visited.add(dirUrl)) continue
                    val entries = runCatching { listDirectory(dirUrl, config.username, password) }.getOrDefault(emptyList())
                    for (entry in entries) {
                        if (entry.isDirectory) {
                            if (depth < maxDepth && entry.url.trimEnd('/') != dirUrl.trimEnd('/')) {
                                queue.add(entry.url to depth + 1)
                            }
                        } else if (isSupportedAudioFile(entry.fileName)) {
                            val title = entry.fileName.substringBeforeLast('.')
                            if (needle.isNotEmpty() && !title.lowercase().contains(needle) && !entry.path.lowercase().contains(needle)) {
                                continue
                            }
                            val ext = entry.fileName.substringAfterLast('.', "").lowercase()
                            tracks.add(
                                SourceSearchResult(
                                    sourceId = config.id,
                                    sourceName = config.name.ifBlank { "WebDAV" },
                                    sourceKind = SourceKind.WEBDAV,
                                    trackId = entry.url,
                                    title = title,
                                    artist = inferParentFolderName(entry.path),
                                    album = "",
                                    durationSec = 0,
                                    artworkUrl = "",
                                    advertisedQuality = qualityTierForExtension(ext),
                                    directStreamUrl = entry.url,
                                ),
                            )
                            if (tracks.size >= maxTracks) break
                        }
                    }
                }
                tracks
            }
        }

    fun resolveStream(
        config: SourceConfig,
        trackUrl: String,
        password: String,
    ): Result<ResolvedSourceStream> =
        runCatching {
            val safeUrl = CleartextGuard.requireAllowedUrl(trackUrl)
            val ext = safeUrl.substringBefore('?').substringAfterLast('.', "").lowercase()
            val headers =
                if (config.username.isNotBlank() || password.isNotBlank()) {
                    mapOf("Authorization" to Credentials.basic(config.username, password))
                } else {
                    emptyMap()
                }
            ResolvedSourceStream(
                sourceId = config.id,
                sourceName = config.name.ifBlank { "WebDAV" },
                url = safeUrl,
                mimeType = mimeTypeForExtension(ext),
                codec = ext,
                container = ext,
                sampleRateHz = 0,
                bitDepth = 0,
                bitrateKbps = 0,
                qualityTier = qualityTierForExtension(ext),
                manifestType = "none",
                allowDownloads = true,
                httpHeaders = headers,
            )
        }

    private fun listDirectory(
        rawUrl: String,
        username: String,
        password: String,
    ): List<WebDavAudioEntry> {
        val safeUrl = CleartextGuard.requireAllowedUrl(rawUrl.trim().trimEnd('/'))
        val reqBuilder =
            Request.Builder()
                .url(safeUrl)
                .method("PROPFIND", PROPFIND_BODY.toRequestBody(XML_MEDIA_TYPE))
                .header("Depth", "1")
                .header("Accept", "application/xml, text/xml")
        if (username.isNotBlank() || password.isNotBlank()) {
            reqBuilder.header("Authorization", Credentials.basic(username, password))
        }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (resp.code !in listOf(200, 207)) {
                throw IOException("WebDAV PROPFIND failed: HTTP ${resp.code}")
            }
            val xml = resp.body?.string() ?: throw IOException("Empty WebDAV response.")
            return parsePropfindResponse(safeUrl, xml)
        }
    }

    companion object {
        private val XML_MEDIA_TYPE = "application/xml; charset=utf-8".toMediaType()
        private const val PROPFIND_BODY =
            """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontentlength/><d:getcontenttype/></d:prop></d:propfind>"""

        private val LOSSLESS_EXTS = setOf("flac", "alac", "wav", "aif", "aiff", "wv", "ape", "dsf", "dff")
        private val LOSSY_EXTS = setOf("mp3", "m4a", "aac", "ogg", "opus", "webm")

        fun isSupportedAudioFile(fileName: String): Boolean {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return ext in LOSSLESS_EXTS || ext in LOSSY_EXTS
        }

        fun qualityTierForExtension(ext: String): AudioQualityTier =
            when (ext.lowercase()) {
                in LOSSLESS_EXTS -> AudioQualityTier.LOSSLESS
                in LOSSY_EXTS -> AudioQualityTier.STANDARD
                else -> AudioQualityTier.UNKNOWN
            }

        private fun mimeTypeForExtension(ext: String): String? =
            when (ext.lowercase()) {
                "flac" -> "audio/flac"
                "wav" -> "audio/wav"
                "mp3" -> "audio/mpeg"
                "m4a", "aac" -> "audio/mp4"
                "ogg", "opus" -> "audio/ogg"
                "webm" -> "audio/webm"
                else -> null
            }

        internal fun parsePropfindResponse(
            baseUrl: String,
            xmlBody: String,
        ): List<WebDavAudioEntry> {
            val dbf =
                DocumentBuilderFactory.newInstance().apply {
                    isNamespaceAware = true
                    runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
                    runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                    runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                    runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                    isExpandEntityReferences = false
                }
            val doc = dbf.newDocumentBuilder().parse(ByteArrayInputStream(xmlBody.toByteArray(Charsets.UTF_8)))
            val baseUri = URI(baseUrl.trimEnd('/') + "/")
            val responses = doc.getElementsByTagNameNS("*", "response")
            val result = mutableListOf<WebDavAudioEntry>()
            for (i in 0 until responses.length) {
                val node = responses.item(i) as? Element ?: continue
                val href = node.getElementsByTagNameNS("*", "href").item(0)?.textContent?.trim() ?: continue
                val resolved = runCatching { baseUri.resolve(href).toString() }.getOrElse { continue }
                val decodedPath = runCatching { URLDecoder.decode(URI(resolved).path, "UTF-8") }.getOrDefault(href)
                val isDir =
                    node.getElementsByTagNameNS("*", "collection").length > 0 || decodedPath.endsWith("/")
                val length = node.getElementsByTagNameNS("*", "getcontentlength").item(0)?.textContent?.trim()?.toLongOrNull() ?: 0L
                val cType = node.getElementsByTagNameNS("*", "getcontenttype").item(0)?.textContent?.trim().orEmpty()
                val fileName = decodedPath.trimEnd('/').substringAfterLast('/')
                if (fileName.isBlank()) continue
                result.add(
                    WebDavAudioEntry(
                        path = decodedPath,
                        url = resolved,
                        fileName = fileName,
                        isDirectory = isDir,
                        contentLength = length,
                        contentType = cType,
                    ),
                )
            }
            return result
        }

        private fun inferParentFolderName(path: String): String {
            val parts = path.trim('/').split('/')
            return if (parts.size >= 2) parts[parts.lastIndex - 1] else "WebDAV"
        }

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .followSslRedirects(false)
                .build()
    }
}
