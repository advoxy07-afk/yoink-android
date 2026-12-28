package com.yoink.downloader.lyrics

import com.yoink.downloader.data.db.DownloadEntity
import com.yoink.downloader.data.db.LyricsDao
import com.yoink.downloader.data.db.LyricsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Serializable
private data class LrclibResponse(
    val syncedLyrics: String? = null,
    val plainLyrics: String? = null,
    val trackName: String? = null,
    val artistName: String? = null,
)

data class ResolvedLyrics(
    val parsed: ParsedLyrics,
    val source: String, // cached, sidecar, imported, lrclib, manual
    val userOffsetMs: Long,
)

/**
 * Priority lyrics discovery engine:
 *   1. Offline Room cache / user-imported / manual lyrics
 *   2. Sidecar local .lrc file next to the downloaded audio file
 *   3. Authorized public LRCLIB API lookup (only when auto-search is enabled; zero scraping)
 * Never fabricates sample lyrics.
 */
class LyricsRepository(private val lyricsDao: LyricsDao) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun loadLyrics(
        entity: DownloadEntity,
        autoSearchOnline: Boolean,
        forceOnlineRefresh: Boolean = false,
    ): ResolvedLyrics? = withContext(Dispatchers.IO) {
        // 1. Offline Room cache
        if (!forceOnlineRefresh) {
            lyricsDao.getByDownloadId(entity.id)?.let { cached ->
                val raw = cached.syncedLrc?.takeIf { it.isNotBlank() } ?: cached.plainText
                val parsed = LrcParser.parse(raw)
                if (parsed.lines.isNotEmpty()) {
                    return@withContext ResolvedLyrics(parsed, cached.source, cached.offsetMs)
                }
            }
        }

        // 2. Sidecar local .lrc file beside downloaded media
        val audioPath = entity.filePath
        if (!audioPath.isNullOrBlank() && !audioPath.startsWith("content://") && !forceOnlineRefresh) {
            val base = audioPath.substringBeforeLast('.')
            val sidecar = File("$base.lrc")
            if (sidecar.exists() && sidecar.length() in 1..512_000) {
                val content = runCatching { sidecar.readText() }.getOrNull()
                val parsed = LrcParser.parse(content)
                if (parsed.lines.isNotEmpty()) {
                    lyricsDao.upsert(
                        LyricsEntity(
                            downloadId = entity.id,
                            syncedLrc = if (parsed.isSynced) content else null,
                            plainText = parsed.plainText,
                            source = "sidecar",
                        )
                    )
                    return@withContext ResolvedLyrics(parsed, "sidecar", 0L)
                }
            }
        }

        // 3. Authorized LRCLIB API (free, no key, respects missing results honestly)
        if (autoSearchOnline || forceOnlineRefresh) {
            val fetched = queryLrclib(entity.title, entity.creator, entity.durationSeconds)
            if (fetched != null) {
                val raw = fetched.syncedLyrics?.takeIf { it.isNotBlank() } ?: fetched.plainLyrics
                val parsed = LrcParser.parse(raw)
                if (parsed.lines.isNotEmpty()) {
                    val savedOffset = lyricsDao.getByDownloadId(entity.id)?.offsetMs ?: 0L
                    lyricsDao.upsert(
                        LyricsEntity(
                            downloadId = entity.id,
                            syncedLrc = fetched.syncedLyrics,
                            plainText = fetched.plainLyrics ?: parsed.plainText,
                            source = "lrclib",
                            offsetMs = savedOffset,
                        )
                    )
                    return@withContext ResolvedLyrics(parsed, "lrclib", savedOffset)
                }
            }
        }

        null
    }

    suspend fun importLyricsText(
        downloadId: String,
        rawText: String,
        source: String = "imported",
    ): ResolvedLyrics? = withContext(Dispatchers.IO) {
        val parsed = LrcParser.parse(rawText)
        if (parsed.lines.isEmpty()) return@withContext null
        lyricsDao.upsert(
            LyricsEntity(
                downloadId = downloadId,
                syncedLrc = if (parsed.isSynced) rawText else null,
                plainText = parsed.plainText,
                source = source,
                offsetMs = 0L,
            )
        )
        ResolvedLyrics(parsed, source, 0L)
    }

    suspend fun saveOffset(downloadId: String, offsetMs: Long) = withContext(Dispatchers.IO) {
        lyricsDao.updateOffset(downloadId, offsetMs)
    }

    suspend fun clearLyrics(downloadId: String) = withContext(Dispatchers.IO) {
        lyricsDao.delete(downloadId)
    }

    private fun queryLrclib(title: String, artist: String, durationSeconds: Int): LrclibResponse? {
        return runCatching {
            val cleanTitle = cleanTrackName(title)
            val cleanArtist = artist
                .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                .replace("VEVO", "", ignoreCase = true)
                .trim()

            val params = buildString {
                append("track_name=").append(URLEncoder.encode(cleanTitle, "UTF-8"))
                if (cleanArtist.isNotBlank()) {
                    append("&artist_name=").append(URLEncoder.encode(cleanArtist, "UTF-8"))
                }
                if (durationSeconds > 0) {
                    append("&duration=").append(durationSeconds)
                }
            }

            val conn = (URL("https://lrclib.net/api/get?$params").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("User-Agent", "YOINK-Android/2.0.0 (https://github.com/advoxy07-afk/yoink-android)")
            }
            try {
                if (conn.responseCode != 200) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                json.decodeFromString<LrclibResponse>(body)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun cleanTrackName(raw: String): String = raw
        .replace(Regex("""\s*[\[(](?:official\s*(?:music\s*)?video|lyric\s*video|lyrics|audio|hd|4k|remastered|official\s*audio)[^)\]]*[\])]""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()
}
