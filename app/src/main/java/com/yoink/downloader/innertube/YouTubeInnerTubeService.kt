/*
 * Native YouTube InnerTube service (home, trending, search, multi-client direct stream ladder,
 * video details, chapters, related videos, captions, comments).
 * Inspired by Flow-Tube/Flow (GPL-3.0, https://github.com/Flow-Tube/Flow).
 */
package com.yoink.downloader.innertube

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.util.concurrent.ConcurrentHashMap

object YouTubeInnerTubeService {

    private val streamCache = ConcurrentHashMap<String, Pair<Long, YtVideoDetails>>()
    private const val STREAM_CACHE_TTL_MS = 20L * 60L * 1000L

    private val chapterLineRegex = Regex("""(?:^|\s)(\d{1,2}:)?(\d{1,2}):(\d{2})\s+[-–—•|]?\s*(.+)""")

    suspend fun getHomeFeed(): Result<List<YtVideo>> =
        InnerTubeClientManager.post(
            client = InnerTubeClient.WEB,
            endpoint = "browse",
            bodyExtras = mapOf("browseId" to JsonPrimitive("FEwhat_to_watch")),
        ).mapCatching { root ->
            val videos = parseVideoRenderers(root)
            if (videos.isNotEmpty()) videos else getTrending().getOrDefault(emptyList())
        }.recoverCatching {
            getTrending().getOrThrow()
        }

    suspend fun getTrending(): Result<List<YtVideo>> =
        InnerTubeClientManager.post(
            client = InnerTubeClient.WEB,
            endpoint = "browse",
            bodyExtras = mapOf("browseId" to JsonPrimitive("FEtrending")),
        ).map { root -> parseVideoRenderers(root) }

    suspend fun searchVideos(
        query: String,
        filter: YtSearchFilter = YtSearchFilter.VIDEOS,
    ): Result<List<YtVideo>> {
        val extras = mutableMapOf<String, kotlinx.serialization.json.JsonElement>(
            "query" to JsonPrimitive(query.trim()),
        )
        filter.param?.let { extras["params"] = JsonPrimitive(java.net.URLDecoder.decode(it, "UTF-8")) }
        return InnerTubeClientManager.post(
            client = InnerTubeClient.WEB,
            endpoint = "search",
            bodyExtras = extras,
        ).map { root -> parseVideoRenderers(root) }
    }

    suspend fun getSuggestions(query: String): List<String> =
        InnerTubeClientManager.getSuggestions(query, isMusic = false)

    /**
     * Multi-client stream extraction ladder adapted from Flow's ClientLadder:
     *   1. VISIONOS (fast token-free direct adaptive + progressive streams)
     *   2. ANDROID_VR (direct streams fallback)
     *   3. TVHTML5_SIMPLY (fallback for embeddable / label-restricted videos)
     */
    suspend fun resolveStreams(videoId: String, forceRefresh: Boolean = false): Result<YtVideoDetails> {
        if (!forceRefresh) {
            streamCache[videoId]?.let { (ts, details) ->
                if (System.currentTimeMillis() - ts < STREAM_CACHE_TTL_MS && details.streams.isNotEmpty()) {
                    return Result.success(details)
                }
            }
        }

        val ladder = listOf(
            InnerTubeClient.VISIONOS,
            InnerTubeClient.ANDROID_VR,
            InnerTubeClient.TVHTML5_SIMPLY,
        )

        var lastError: Throwable? = null
        var bestDetails: YtVideoDetails? = null

        for (client in ladder) {
            val res = InnerTubeClientManager.post(
                client = client,
                endpoint = "player",
                bodyExtras = mapOf(
                    "videoId" to JsonPrimitive(videoId),
                    "contentCheckOk" to JsonPrimitive(true),
                    "racyCheckOk" to JsonPrimitive(true),
                ),
            )
            val root = res.getOrNull()
            if (root == null) {
                lastError = res.exceptionOrNull()
                continue
            }

            val parsed = parsePlayerResponse(videoId, root, client)
            if (parsed.streams.isNotEmpty()) {
                bestDetails = parsed
                break
            }
        }

        val details = bestDetails
            ?: return Result.failure(lastError ?: IllegalStateException("No playable direct streams returned by YouTube."))

        // Enrich with watch-next metadata (related videos, chapters, like count)
        val enriched = runCatching {
            val nextRoot = InnerTubeClientManager.post(
                client = InnerTubeClient.WEB,
                endpoint = "next",
                bodyExtras = mapOf("videoId" to JsonPrimitive(videoId)),
            ).getOrNull()
            if (nextRoot != null) {
                val related = parseCompactVideoRenderers(nextRoot)
                    .ifEmpty { parseVideoRenderers(nextRoot) }
                    .filter { it.id != videoId }
                val chapters = parseChapters(nextRoot, details.description)
                val likes = extractLikeCount(nextRoot)
                val subs = extractSubscriberCount(nextRoot)
                details.copy(
                    chapters = chapters,
                    relatedVideos = related,
                    likeCountText = likes,
                    subscriberCountText = subs,
                )
            } else {
                details.copy(chapters = parseChaptersFromDescription(details.description))
            }
        }.getOrDefault(details)

        streamCache[videoId] = System.currentTimeMillis() to enriched
        return Result.success(enriched)
    }

    suspend fun getWatchDetailsOnly(videoId: String): Result<YtVideoDetails> {
        val nextRes = InnerTubeClientManager.post(
            client = InnerTubeClient.WEB,
            endpoint = "next",
            bodyExtras = mapOf("videoId" to JsonPrimitive(videoId)),
        )
        return nextRes.map { nextRoot ->
            val related = parseCompactVideoRenderers(nextRoot)
                .ifEmpty { parseVideoRenderers(nextRoot) }
                .filter { it.id != videoId }
            val chapters = parseChapters(nextRoot, "")
            YtVideoDetails(
                video = YtVideo(id = videoId, title = "", channelName = ""),
                chapters = chapters,
                relatedVideos = related,
                likeCountText = extractLikeCount(nextRoot),
                subscriberCountText = extractSubscriberCount(nextRoot),
            )
        }
    }

    suspend fun getComments(videoId: String): Result<List<YtComment>> {
        val nextRes = InnerTubeClientManager.post(
            client = InnerTubeClient.WEB,
            endpoint = "next",
            bodyExtras = mapOf("videoId" to JsonPrimitive(videoId)),
        )
        val root = nextRes.getOrElse { return Result.failure(it) }
        val continuation = findCommentsContinuation(root)
            ?: return Result.success(emptyList())

        return InnerTubeClientManager.post(
            client = InnerTubeClient.WEB,
            endpoint = "next",
            bodyExtras = mapOf("continuation" to JsonPrimitive(continuation)),
        ).map { commentRoot ->
            val renderers = commentRoot.findAllObjects("commentRenderer")
            val fromRenderers = renderers.mapNotNull { c ->
                val id = c.str("commentId") ?: return@mapNotNull null
                val author = c.readText("authorText")
                val text = c.readText("contentText")
                if (text.isBlank()) return@mapNotNull null
                YtComment(
                    id = id,
                    author = author.ifBlank { "Viewer" },
                    authorAvatarUrl = c.bestThumbUrl("authorThumbnail"),
                    text = text,
                    likeCountText = c.readText("voteCount"),
                    publishedText = c.readText("publishedTimeText"),
                )
            }
            if (fromRenderers.isNotEmpty()) {
                fromRenderers
            } else {
                // Newer entity-payload comment format
                commentRoot.findAllObjects("commentEntityPayload").mapNotNull { payload ->
                    val props = payload.obj("properties") ?: return@mapNotNull null
                    val id = props.str("commentId") ?: return@mapNotNull null
                    val content = props.obj("content")?.str("content").orEmpty()
                    if (content.isBlank()) return@mapNotNull null
                    val authorObj = payload.obj("author")
                    YtComment(
                        id = id,
                        author = authorObj?.str("displayName").orEmpty().ifBlank { "Viewer" },
                        authorAvatarUrl = authorObj?.str("avatarThumbnailUrl"),
                        text = content,
                        likeCountText = payload.obj("toolbar")?.str("likeCountNotliked").orEmpty(),
                        publishedText = props.str("publishedTime").orEmpty(),
                    )
                }
            }
        }
    }

    private fun parsePlayerResponse(
        videoId: String,
        root: JsonObject,
        client: InnerTubeClient,
    ): YtVideoDetails {
        val vd = root.obj("videoDetails")
        val streaming = root.obj("streamingData")
        val formats = mutableListOf<YtStreamFormat>()

        fun addFormats(arr: kotlinx.serialization.json.JsonArray?) {
            arr?.forEach { el ->
                val f = el.objOrNull() ?: return@forEach
                val directUrl = f.str("url") ?: return@forEach // skip ciphered URLs safely
                val mime = f.str("mimeType").orEmpty()
                val hasVideo = mime.startsWith("video/", true)
                val hasAudio = mime.startsWith("audio/", true) || f.intVal("audioChannels") != null ||
                    (hasVideo && f.str("audioQuality") != null)
                val itag = f.intVal("itag") ?: 0
                val width = f.intVal("width") ?: 0
                val height = f.intVal("height") ?: 0
                val bitrate = f.intVal("bitrate") ?: 0
                val fps = f.intVal("fps") ?: 0
                val length = f.str("contentLength")?.toLongOrNull() ?: f.longVal("contentLength") ?: 0L
                val isProg = hasVideo && (mime.contains("mp4a", true) || mime.contains("vorbis", true) || mime.contains("opus", true) || f.str("audioQuality") != null)
                formats.add(
                    YtStreamFormat(
                        itag = itag,
                        url = directUrl,
                        mimeType = mime,
                        width = width,
                        height = height,
                        bitrate = bitrate,
                        fps = fps,
                        qualityLabel = f.str("qualityLabel").orEmpty(),
                        hasVideo = hasVideo,
                        hasAudio = hasAudio || isProg,
                        contentLength = length,
                        clientUsed = client,
                    )
                )
            }
        }

        addFormats(streaming?.arr("formats"))
        addFormats(streaming?.arr("adaptiveFormats"))

        val captions = root.obj("captions")
            ?.obj("playerCaptionsTracklistRenderer")
            ?.arr("captionTracks")
            .orEmpty()
            .mapNotNull { el ->
                val c = el.objOrNull() ?: return@mapNotNull null
                val url = c.str("baseUrl") ?: return@mapNotNull null
                val code = c.str("languageCode") ?: "en"
                val name = c.readText("name").ifBlank { code }
                YtCaptionTrack(
                    languageCode = code,
                    name = name,
                    baseUrl = url,
                    isAutoGenerated = c.str("kind") == "asr",
                )
            }

        val durationSec = vd?.str("lengthSeconds")?.toIntOrNull() ?: 0
        val title = vd?.str("title").orEmpty()
        val channel = vd?.str("author").orEmpty()
        val channelId = vd?.str("channelId")
        val thumb = vd?.bestThumbUrl("thumbnail")
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        val viewCount = vd?.str("viewCount")?.toLongOrNull()?.let { formatViews(it) }.orEmpty()

        return YtVideoDetails(
            video = YtVideo(
                id = videoId,
                title = title,
                channelName = channel,
                channelId = channelId,
                thumbnailUrl = thumb,
                durationSeconds = durationSec,
                viewCountText = viewCount,
                isLive = vd?.str("isLiveContent") == "true" && durationSec == 0,
            ),
            description = vd?.str("shortDescription").orEmpty(),
            captions = captions,
            streams = formats,
            clientUsed = client,
        )
    }

    private fun parseVideoRenderers(root: JsonObject): List<YtVideo> {
        val out = mutableListOf<YtVideo>()
        val seen = mutableSetOf<String>()
        val objects = root.findAllObjects("videoRenderer") +
            root.findAllObjects("gridVideoRenderer") +
            root.findAllObjects("reelItemRenderer")

        objects.forEach { v ->
            val id = v.str("videoId") ?: return@forEach
            if (!seen.add(id)) return@forEach
            val title = v.readText("title").ifBlank { v.readText("headline") }
            if (title.isBlank()) return@forEach
            val channel = v.readText("ownerText").ifBlank { v.readText("shortBylineText") }
            val channelId = v.obj("ownerText")?.arr("runs")?.firstOrNull()
                ?.objOrNull()?.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")
            val durText = v.readText("lengthText")
            val avatar = v.obj("channelThumbnailSupportedRenderers")
                ?.obj("channelThumbnailWithLinkRenderer")
                ?.bestThumbUrl("thumbnail")
            val thumb = v.bestThumbUrl("thumbnail") ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"
            val views = v.readText("shortViewCountText").ifBlank { v.readText("viewCountText") }
            val published = v.readText("publishedTimeText")
            val isLive = durText.equals("LIVE", true) || views.contains("watching", true)
            val isShort = v.obj("navigationEndpoint")?.obj("reelWatchEndpoint") != null
            out.add(
                YtVideo(
                    id = id,
                    title = title,
                    channelName = channel,
                    channelId = channelId,
                    channelAvatarUrl = avatar,
                    thumbnailUrl = thumb,
                    durationSeconds = parseDurationSeconds(durText),
                    durationText = durText,
                    viewCountText = views,
                    publishedText = published,
                    isShort = isShort,
                    isLive = isLive,
                )
            )
        }
        return out
    }

    private fun parseCompactVideoRenderers(root: JsonObject): List<YtVideo> {
        val out = mutableListOf<YtVideo>()
        val seen = mutableSetOf<String>()
        root.findAllObjects("compactVideoRenderer").forEach { v ->
            val id = v.str("videoId") ?: return@forEach
            if (!seen.add(id)) return@forEach
            val title = v.readText("title")
            if (title.isBlank()) return@forEach
            val durText = v.readText("lengthText")
            out.add(
                YtVideo(
                    id = id,
                    title = title,
                    channelName = v.readText("longBylineText").ifBlank { v.readText("shortBylineText") },
                    thumbnailUrl = v.bestThumbUrl("thumbnail") ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                    durationSeconds = parseDurationSeconds(durText),
                    durationText = durText,
                    viewCountText = v.readText("shortViewCountText").ifBlank { v.readText("viewCountText") },
                    publishedText = v.readText("publishedTimeText"),
                )
            )
        }
        return out
    }

    private fun parseChapters(nextRoot: JsonObject, description: String): List<YtChapter> {
        val chapters = nextRoot.findAllObjects("chapterRenderer").mapNotNull { c ->
            val title = c.readText("title")
            val startMs = c.longVal("timeRangeStartMillis") ?: c.intVal("timeRangeStartMillis")?.toLong() ?: return@mapNotNull null
            if (title.isBlank()) return@mapNotNull null
            YtChapter(title = title, startMs = startMs, thumbnailUrl = c.bestThumbUrl("thumbnail"))
        }.distinctBy { it.startMs }.sortedBy { it.startMs }
        return chapters.ifEmpty { parseChaptersFromDescription(description) }
    }

    fun parseChaptersFromDescription(description: String): List<YtChapter> {
        if (description.isBlank()) return emptyList()
        val parsed = mutableListOf<YtChapter>()
        description.lineSequence().forEach { line ->
            val m = chapterLineRegex.find(line.trim()) ?: return@forEach
            val h = m.groupValues[1].trimEnd(':').toLongOrNull() ?: 0L
            val min = m.groupValues[2].toLongOrNull() ?: return@forEach
            val sec = m.groupValues[3].toLongOrNull() ?: return@forEach
            val title = m.groupValues[4].trim()
            if (title.length in 2..80) {
                parsed.add(YtChapter(title = title, startMs = (h * 3600 + min * 60 + sec) * 1000L))
            }
        }
        return if (parsed.size >= 2) parsed.distinctBy { it.startMs }.sortedBy { it.startMs } else emptyList()
    }

    private fun findCommentsContinuation(root: JsonObject): String? {
        root.findAllObjects("itemSectionRenderer").forEach { section ->
            if (section.str("targetId") == "comments-section") {
                return section.findAllObjects("continuationCommand").firstOrNull()?.str("token")
            }
        }
        return null
    }

    private fun extractLikeCount(root: JsonObject): String {
        val btn = root.findAllObjects("likeButtonViewModel").firstOrNull()
        val t = btn?.findAllObjects("buttonViewModel")?.firstOrNull()?.str("title").orEmpty()
        if (t.isNotBlank() && t != "Like") return t
        return ""
    }

    private fun extractSubscriberCount(root: JsonObject): String =
        root.findAllObjects("videoOwnerRenderer").firstOrNull()?.readText("subscriberCountText").orEmpty()

    private fun formatViews(count: Long): String = when {
        count >= 1_000_000_000L -> String.format("%.1fB views", count / 1_000_000_000.0)
        count >= 1_000_000L -> String.format("%.1fM views", count / 1_000_000.0)
        count >= 1_000L -> String.format("%.1fK views", count / 1_000.0)
        else -> "$count views"
    }
}
