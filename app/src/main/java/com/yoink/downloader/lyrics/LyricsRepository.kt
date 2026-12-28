package com.yoink.downloader.lyrics

import com.yoink.downloader.innertube.YouTubeMusicService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

@Serializable
data class LrclibResponse(
    val id: Long = 0,
    val syncedLyrics: String? = null,
    val plainLyrics: String? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val duration: Double? = null,
)

data class ResolvedLyrics(
    val parsed: ParsedLyrics,
    val source: String, // cached, sidecar, imported, youtube_music, lrclib, manual
    val userOffsetMs: Long,
)

/**
 * Multi-source priority lyrics discovery engine:
 *   1. Offline Room cache / user-imported / manual lyrics
 *   2. Sidecar local .lrc file next to downloaded audio
 *   3. Native YouTube Music timed lyrics (via ANDROID_MUSIC when videoId is known)
 *   4. Authorized public LRCLIB API (/api/get exact + /api/search fuzzy with duration verification)
 * Never fabricates sample lyrics.
 */
class LyricsRepository(private val lyricsDao: com.yoink.downloader.data.db.LyricsDao) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun loadLyricsForTrack(
        mediaId: String,
        title: String,
        artist: String,
        durationSeconds: Int,
        localFilePath: String? = null,
        videoId: String? = null,
        autoSearchOnline: Boolean = true,
        forceOnlineRefresh: Boolean = false,
    ): ResolvedLyrics? = withContext(Dispatchers.IO) {
        // 1. Offline Room cache
        if (!forceOnlineRefresh) {
            lyricsDao.getByDownloadId(mediaId)?.let { cached ->
                val raw = cached.syncedLrc?.takeIf { it.isNotBlank() } ?: cached.plainText
                val parsed = parseAuto(raw)
                if (parsed.lines.isNotEmpty()) {
                    return@withContext ResolvedLyrics(parsed, cached.source, cached.offsetMs)
                }
            }
        }

        // 2. Sidecar local .lrc file beside downloaded media
        if (!localFilePath.isNullOrBlank() && !localFilePath.startsWith("content://") && !forceOnlineRefresh) {
            val base = localFilePath.substringBeforeLast('.')
            val sidecar = File("$base.lrc")
            if (sidecar.exists() && sidecar.length() in 1..512_000) {
                val content = runCatching { sidecar.readText() }.getOrNull()
                val parsed = parseAuto(content)
                if (parsed.lines.isNotEmpty()) {
                    lyricsDao.upsert(
                        com.yoink.downloader.data.db.LyricsEntity(
                            downloadId = mediaId,
                            syncedLrc = if (parsed.isSynced) content else null,
                            plainText = parsed.plainText,
                            source = "sidecar",
                        )
                    )
                    return@withContext ResolvedLyrics(parsed, "sidecar", 0L)
                }
            }
        }

        if (!autoSearchOnline && !forceOnlineRefresh) return@withContext null

        val savedOffset = lyricsDao.getByDownloadId(mediaId)?.offsetMs ?: 0L

        // 3. Native YouTube Music timed lyrics (highest match precision for YT/YTM tracks)
        if (!videoId.isNullOrBlank()) {
            val ytRes = YouTubeMusicService.getTimedLyrics(videoId).getOrNull()
            if (ytRes != null) {
                val (text, isTimed) = ytRes
                val parsed = parseAuto(text)
                if (parsed.lines.isNotEmpty()) {
                    lyricsDao.upsert(
                        com.yoink.downloader.data.db.LyricsEntity(
                            downloadId = mediaId,
                            syncedLrc = if (isTimed) text else null,
                            plainText = parsed.plainText,
                            source = "youtube_music",
                            offsetMs = savedOffset,
                        )
                    )
                    if (isTimed) {
                        return@withContext ResolvedLyrics(parsed, "youtube_music", savedOffset)
                    }
                }
            }
        }

        // 4. LRCLIB exact /get + fuzzy /search fallback
        val fetched = queryLrclib(title, artist, durationSeconds)
            ?: searchLrclib(title, artist).firstOrNull { candidate ->
                val durMatch = durationSeconds <= 0 || candidate.duration == null ||
                    abs(candidate.duration - durationSeconds) <= 8.0
                durMatch && (!candidate.syncedLyrics.isNullOrBlank() || !candidate.plainLyrics.isNullOrBlank())
            }

        if (fetched != null) {
            val raw = fetched.syncedLyrics?.takeIf { it.isNotBlank() } ?: fetched.plainLyrics
            val parsed = parseAuto(raw)
            if (parsed.lines.isNotEmpty()) {
                lyricsDao.upsert(
                    com.yoink.downloader.data.db.LyricsEntity(
                        downloadId = mediaId,
                        syncedLrc = fetched.syncedLyrics,
                        plainText = fetched.plainLyrics ?: parsed.plainText,
                        source = "lrclib",
                        offsetMs = savedOffset,
                    )
                )
                return@withContext ResolvedLyrics(parsed, "lrclib", savedOffset)
            }
        }

        // Fall back to cached plain YouTube Music lyrics if LRCLIB had nothing
        lyricsDao.getByDownloadId(mediaId)?.let { cached ->
            val raw = cached.syncedLrc?.takeIf { it.isNotBlank() } ?: cached.plainText
            val parsed = parseAuto(raw)
            if (parsed.lines.isNotEmpty()) {
                return@withContext ResolvedLyrics(parsed, cached.source, cached.offsetMs)
            }
        }

        null
    }

    suspend fun searchLrclibOnline(query: String): List<LrclibResponse> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val conn = (URL("https://lrclib.net/api/search?q=$encoded").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "YOINK-Android/2.2.0 (https://github.com/advoxy07-afk/yoink-android)")
            }
            try {
                if (conn.responseCode != 200) return@runCatching emptyList()
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                json.decodeFromString<List<LrclibResponse>>(body).take(12)
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    suspend fun loadLyrics(
        entity: com.yoink.downloader.data.db.DownloadEntity,
        autoSearchOnline: Boolean,
        forceOnlineRefresh: Boolean = false,
    ): ResolvedLyrics? = loadLyricsForTrack(
        mediaId = entity.id,
        title = entity.title,
        artist = entity.creator,
        durationSeconds = entity.durationSeconds,
        localFilePath = entity.filePath,
        videoId = extractVideoId(entity.url),
        autoSearchOnline = autoSearchOnline,
        forceOnlineRefresh = forceOnlineRefresh,
    )

    suspend fun importLyricsText(
        downloadId: String,
        rawText: String,
        source: String = "imported",
    ): ResolvedLyrics? = withContext(Dispatchers.IO) {
        val parsed = parseAuto(rawText)
        if (parsed.lines.isEmpty()) return@withContext null
        lyricsDao.upsert(
            com.yoink.downloader.data.db.LyricsEntity(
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

    private fun parseAuto(raw: String?): ParsedLyrics {
        if (raw.isNullOrBlank()) return ParsedLyrics(emptyList(), false)
        TtmlParser.parse(raw)?.let { return it }
        return LrcParser.parse(raw)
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
                setRequestProperty("User-Agent", "YOINK-Android/2.2.0 (https://github.com/advoxy07-afk/yoink-android)")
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

    private fun searchLrclib(title: String, artist: String): List<LrclibResponse> {
        val clean = "${cleanTrackName(title)} ${artist.replace(" - Topic", "")}".trim()
        return runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val conn = (URL("https://lrclib.net/api/search?q=$encoded").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("User-Agent", "YOINK-Android/2.2.0 (https://github.com/advoxy07-afk/yoink-android)")
            }
            try {
                if (conn.responseCode != 200) return@runCatching emptyList()
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                json.decodeFromString<List<LrclibResponse>>(body)
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    private fun extractVideoId(url: String): String? {
        val m1 = Regex("""[?&]v=([a-zA-Z0-9_-]{11})""").find(url)
        if (m1 != null) return m1.groupValues[1]
        val m2 = Regex("""youtu\.be/([a-zA-Z0-9_-]{11})""").find(url)
        if (m2 != null) return m2.groupValues[1]
        return null
    }

    private fun cleanTrackName(raw: String): String = raw
        .replace(Regex("""\s*[\[(](?:official\s*(?:music\s*)?video|lyric\s*video|lyrics|audio|hd|4k|remastered|official\s*audio)[^)\]]*[\])]""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()
}
