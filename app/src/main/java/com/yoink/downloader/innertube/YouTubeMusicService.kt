/*
 * Native YouTube Music InnerTube service (WEB_REMIX + ANDROID_MUSIC timed lyrics).
 * Inspired by ReChord / BitChord (GPL-3.0, https://github.com/dabestakoh/ReChord)
 * and Flow-Tube/Flow (GPL-3.0).
 */
package com.yoink.downloader.innertube

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object YouTubeMusicService {

    suspend fun getHomeShelves(): Result<List<YtMusicShelf>> =
        InnerTubeClientManager.post(
            client = InnerTubeClient.WEB_REMIX,
            endpoint = "browse",
            bodyExtras = mapOf("browseId" to JsonPrimitive("FEmusic_home")),
        ).map { root -> parseShelves(root) }

    suspend fun getExploreShelves(): Result<List<YtMusicShelf>> =
        InnerTubeClientManager.post(
            client = InnerTubeClient.WEB_REMIX,
            endpoint = "browse",
            bodyExtras = mapOf("browseId" to JsonPrimitive("FEmusic_explore")),
        ).map { root -> parseShelves(root) }

    suspend fun getChartsShelves(): Result<List<YtMusicShelf>> =
        InnerTubeClientManager.post(
            client = InnerTubeClient.WEB_REMIX,
            endpoint = "browse",
            bodyExtras = mapOf("browseId" to JsonPrimitive("FEmusic_charts")),
        ).map { root -> parseShelves(root) }

    suspend fun getMoodsAndGenres(): Result<List<YtMusicItem>> =
        InnerTubeClientManager.post(
            client = InnerTubeClient.WEB_REMIX,
            endpoint = "browse",
            bodyExtras = mapOf("browseId" to JsonPrimitive("FEmusic_moods_and_genres")),
        ).map { root ->
            val out = mutableListOf<YtMusicItem>()
            root.findAllObjects("musicNavigationButtonRenderer").forEach { btn ->
                val title = btn.readText("buttonText")
                val browse = btn.obj("clickCommand")?.obj("browseEndpoint")
                val browseId = browse?.str("browseId") ?: return@forEach
                val params = browse.str("params")
                if (title.isNotBlank()) {
                    out.add(
                        YtMusicItem(
                            id = browseId,
                            type = YtMusicItemType.MOOD,
                            title = title,
                            subtitle = "Mood & Genre",
                            params = params,
                        )
                    )
                }
            }
            out
        }

    suspend fun getMoodShelves(browseId: String, params: String?): Result<List<YtMusicShelf>> {
        val extras = mutableMapOf<String, JsonElement>("browseId" to JsonPrimitive(browseId))
        if (!params.isNullOrBlank()) extras["params"] = JsonPrimitive(params)
        return InnerTubeClientManager.post(
            client = InnerTubeClient.WEB_REMIX,
            endpoint = "browse",
            bodyExtras = extras,
        ).map { parseShelves(it) }
    }

    suspend fun search(
        query: String,
        filter: YtMusicSearchFilter = YtMusicSearchFilter.ALL,
    ): Result<List<YtMusicItem>> {
        val extras = mutableMapOf<String, JsonElement>("query" to JsonPrimitive(query.trim()))
        filter.param?.let { extras["params"] = JsonPrimitive(java.net.URLDecoder.decode(it, "UTF-8")) }
        return InnerTubeClientManager.post(
            client = InnerTubeClient.WEB_REMIX,
            endpoint = "search",
            bodyExtras = extras,
        ).map { root ->
            val items = mutableListOf<YtMusicItem>()
            root.findAllObjects("musicCardShelfRenderer").forEach { card ->
                parseCardShelfItem(card)?.let { items.add(it) }
            }
            root.findAllObjects("musicResponsiveListItemRenderer").forEach { row ->
                parseResponsiveRow(row)?.let { items.add(it) }
            }
            items.distinctBy { "${it.type}:${it.id}" }
        }
    }

    suspend fun getSuggestions(query: String): List<String> =
        InnerTubeClientManager.getSuggestions(query, isMusic = true)

    suspend fun getCollectionDetail(browseId: String): Result<YtMusicCollectionDetail> =
        InnerTubeClientManager.post(
            client = InnerTubeClient.WEB_REMIX,
            endpoint = "browse",
            bodyExtras = mapOf("browseId" to JsonPrimitive(browseId)),
        ).map { root ->
            val header = root.findAllObjects("musicResponsiveHeaderRenderer").firstOrNull()
                ?: root.findAllObjects("musicDetailHeaderRenderer").firstOrNull()
                ?: root.findAllObjects("musicImmersiveHeaderRenderer").firstOrNull()

            val title = header?.readText("title").orEmpty().ifBlank { "Collection" }
            val subtitle = header?.readText("subtitle").orEmpty()
            val description = header?.readText("description").orEmpty()
            val artwork = header?.bestThumbUrl("thumbnail")

            val type = when {
                browseId.startsWith("MPRE") || browseId.startsWith("OLAK") -> YtMusicItemType.ALBUM
                browseId.startsWith("UC") -> YtMusicItemType.ARTIST
                else -> YtMusicItemType.PLAYLIST
            }

            val tracks = root.findAllObjects("musicResponsiveListItemRenderer")
                .mapNotNull { row ->
                    val parsed = parseResponsiveRow(row) ?: return@mapNotNull null
                    if (parsed.type == YtMusicItemType.SONG || parsed.type == YtMusicItemType.VIDEO) {
                        parsed.copy(
                            artworkUrl = parsed.artworkUrl ?: artwork,
                            artistName = parsed.artistName.ifBlank { if (type == YtMusicItemType.ARTIST) title else subtitle },
                            albumName = parsed.albumName.ifBlank { if (type == YtMusicItemType.ALBUM) title else "" },
                        )
                    } else null
                }
                .distinctBy { it.id }

            val shelves = parseShelves(root)

            YtMusicCollectionDetail(
                id = browseId,
                title = title,
                subtitle = subtitle,
                description = description,
                artworkUrl = artwork,
                type = type,
                tracks = tracks,
                shelves = shelves,
            )
        }

    /**
     * Fetches related / radio autoplay queue tracks for continuous YouTube Music playback.
     */
    suspend fun getRadioQueue(videoId: String): Result<List<YtMusicItem>> =
        InnerTubeClientManager.post(
            client = InnerTubeClient.WEB_REMIX,
            endpoint = "next",
            bodyExtras = mapOf(
                "videoId" to JsonPrimitive(videoId),
                "playlistId" to JsonPrimitive("RDAMVM$videoId"),
                "enablePersistentPlaylistPanel" to JsonPrimitive(true),
                "isAudioOnly" to JsonPrimitive(true),
            ),
        ).map { root ->
            root.findAllObjects("playlistPanelVideoRenderer").mapNotNull { v ->
                val id = v.str("videoId") ?: return@mapNotNull null
                val title = v.readText("title")
                if (title.isBlank()) return@mapNotNull null
                val longByline = v.readText("longBylineText").ifBlank { v.readText("shortBylineText") }
                val durText = v.readText("lengthText")
                val artist = longByline.substringBefore(" • ").trim()
                val thumb = v.bestThumbUrl("thumbnail")
                YtMusicItem(
                    id = id,
                    type = YtMusicItemType.SONG,
                    title = title,
                    subtitle = longByline.ifBlank { artist },
                    artistName = artist,
                    artworkUrl = thumb,
                    durationSeconds = parseDurationSeconds(durText),
                    durationText = durText,
                )
            }.distinctBy { it.id }
        }

    /**
     * Fetches native YouTube Music lyrics using ANDROID_MUSIC client (only client returning timed lines).
     * Returns raw text formatted as LRC when timestamps exist, or plain text otherwise.
     */
    suspend fun getTimedLyrics(videoId: String): Result<Pair<String, Boolean>> {
        val nextRoot = InnerTubeClientManager.post(
            client = InnerTubeClient.ANDROID_MUSIC,
            endpoint = "next",
            bodyExtras = mapOf("videoId" to JsonPrimitive(videoId)),
        ).getOrElse { return Result.failure(it) }

        val lyricsBrowseId = nextRoot.findAllObjects("tabRenderer").firstOrNull { tab ->
            val t = tab.str("title").orEmpty()
            t.equals("Lyrics", ignoreCase = true)
        }?.obj("endpoint")?.obj("browseEndpoint")?.str("browseId")
            ?: return Result.failure(NoSuchElementException("No lyrics tab for this track"))

        return InnerTubeClientManager.post(
            client = InnerTubeClient.ANDROID_MUSIC,
            endpoint = "browse",
            bodyExtras = mapOf("browseId" to JsonPrimitive(lyricsBrowseId)),
        ).mapCatching { root ->
            val timedLines = root.findAllObjects("timedLyricsData")
            if (timedLines.isNotEmpty()) {
                val lrc = buildString {
                    timedLines.forEach { entry ->
                        val text = entry.str("lyricLine").orEmpty().trim()
                        val startMs = entry.obj("cueRange")?.str("startTimeMilliseconds")?.toLongOrNull()
                            ?: entry.obj("cueRange")?.longVal("startTimeMilliseconds")
                            ?: return@forEach
                        if (text.isNotEmpty()) {
                            val min = startMs / 60_000L
                            val sec = (startMs % 60_000L) / 1_000L
                            val cs = (startMs % 1_000L) / 10L
                            appendLine(String.format("[%02d:%02d.%02d]%s", min, sec, cs, text))
                        }
                    }
                }.trim()
                if (lrc.isNotBlank()) return@mapCatching lrc to true
            }

            // Fallback: plain lyrics shelf
            val desc = root.findAllObjects("musicDescriptionShelfRenderer").firstOrNull()
                ?.readText("description").orEmpty().trim()
            if (desc.isNotBlank()) return@mapCatching desc to false

            throw NoSuchElementException("Empty lyrics payload")
        }
    }

    private fun parseShelves(root: JsonObject): List<YtMusicShelf> {
        val shelves = mutableListOf<YtMusicShelf>()
        root.findAllObjects("musicCarouselShelfRenderer").forEach { shelf ->
            val title = shelf.obj("header")
                ?.obj("musicCarouselShelfBasicHeaderRenderer")
                ?.readText("title")
                .orEmpty()
            val contents = shelf.arr("contents") ?: return@forEach
            val items = mutableListOf<YtMusicItem>()
            contents.forEach { el ->
                val obj = el.objOrNull() ?: return@forEach
                obj.obj("musicTwoRowItemRenderer")?.let { twoRow ->
                    parseTwoRowItem(twoRow)?.let { items.add(it) }
                }
                obj.obj("musicResponsiveListItemRenderer")?.let { row ->
                    parseResponsiveRow(row)?.let { items.add(it) }
                }
            }
            if (items.isNotEmpty()) {
                shelves.add(YtMusicShelf(title = title.ifBlank { "Recommended" }, items = items))
            }
        }
        return shelves
    }

    private fun parseTwoRowItem(item: JsonObject): YtMusicItem? {
        val title = item.readText("title")
        if (title.isBlank()) return null
        val subtitle = item.readText("subtitle")
        val art = item.bestThumbUrl("thumbnailRenderer") ?: item.bestThumbUrl("thumbnail")
        val nav = item.obj("navigationEndpoint")
        val watchVideoId = nav?.obj("watchEndpoint")?.str("videoId")
        val browseId = nav?.obj("browseEndpoint")?.str("browseId")

        val type: YtMusicItemType
        val id: String
        when {
            !watchVideoId.isNullOrBlank() -> {
                id = watchVideoId
                type = if (subtitle.contains("views", true)) YtMusicItemType.VIDEO else YtMusicItemType.SONG
            }
            !browseId.isNullOrBlank() -> {
                id = browseId
                type = when {
                    browseId.startsWith("MPRE") || browseId.startsWith("OLAK") -> YtMusicItemType.ALBUM
                    browseId.startsWith("UC") -> YtMusicItemType.ARTIST
                    else -> YtMusicItemType.PLAYLIST
                }
            }
            else -> return null
        }

        val artist = subtitle.substringBefore(" • ").trim()
        return YtMusicItem(
            id = id,
            type = type,
            title = title,
            subtitle = subtitle,
            artistName = artist,
            artworkUrl = art,
        )
    }

    private fun parseCardShelfItem(card: JsonObject): YtMusicItem? {
        val title = card.readText("title")
        if (title.isBlank()) return null
        val subtitle = card.readText("subtitle")
        val art = card.bestThumbUrl("thumbnail")
        val nav = card.obj("onTap") ?: card.obj("title")?.arr("runs")?.firstOrNull()?.objOrNull()?.obj("navigationEndpoint")
        val watchId = nav?.obj("watchEndpoint")?.str("videoId")
        val browseId = nav?.obj("browseEndpoint")?.str("browseId")
        val (id, type) = when {
            !watchId.isNullOrBlank() -> watchId to YtMusicItemType.SONG
            !browseId.isNullOrBlank() -> browseId to when {
                browseId.startsWith("UC") -> YtMusicItemType.ARTIST
                browseId.startsWith("MPRE") -> YtMusicItemType.ALBUM
                else -> YtMusicItemType.PLAYLIST
            }
            else -> return null
        }
        return YtMusicItem(
            id = id,
            type = type,
            title = title,
            subtitle = subtitle,
            artistName = subtitle.substringAfter(" • ", subtitle).substringBefore(" • ").trim(),
            artworkUrl = art,
        )
    }

    private fun parseResponsiveRow(row: JsonObject): YtMusicItem? {
        val flexCols = row.arr("flexColumns") ?: return null
        val titleCol = flexCols.getOrNull(0)?.objOrNull()
            ?.obj("musicResponsiveListItemFlexColumnRenderer")
            ?.obj("text")
        val title = titleCol?.readText("runs")?.takeIf { it.isNotBlank() }
            ?: titleCol?.arr("runs")?.mapNotNull { it.objOrNull()?.str("text") }?.joinToString("").orEmpty()
        if (title.isBlank()) return null

        val subtitleRuns = flexCols.getOrNull(1)?.objOrNull()
            ?.obj("musicResponsiveListItemFlexColumnRenderer")
            ?.obj("text")?.arr("runs").orEmpty()
        val subtitle = subtitleRuns.mapNotNull { it.objOrNull()?.str("text") }.joinToString("")

        var artistName = ""
        var artistId: String? = null
        var albumName = ""
        var albumId: String? = null
        var durationText = ""

        subtitleRuns.forEach { el ->
            val run = el.objOrNull() ?: return@forEach
            val txt = run.str("text").orEmpty().trim()
            val bid = run.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")
            when {
                bid?.startsWith("UC") == true && artistId == null -> {
                    artistName = txt
                    artistId = bid
                }
                bid?.startsWith("MPRE") == true && albumId == null -> {
                    albumName = txt
                    albumId = bid
                }
                txt.matches(Regex("""\d{1,2}:\d{2}(:\d{2})?""")) -> durationText = txt
            }
        }
        if (artistName.isBlank()) {
            artistName = subtitle.substringBefore(" • ").trim()
        }

        // Video ID from overlay, playlistItemData, or navigationEndpoint
        val videoId = row.obj("playlistItemData")?.str("videoId")
            ?: row.obj("overlay")?.findAllObjects("watchEndpoint")?.firstOrNull()?.str("videoId")
            ?: titleCol?.arr("runs")?.firstOrNull()?.objOrNull()?.obj("navigationEndpoint")?.obj("watchEndpoint")?.str("videoId")

        val browseId = row.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")

        val (id, type) = when {
            !videoId.isNullOrBlank() -> videoId to (if (subtitle.contains("views", true)) YtMusicItemType.VIDEO else YtMusicItemType.SONG)
            !browseId.isNullOrBlank() -> browseId to when {
                browseId.startsWith("UC") -> YtMusicItemType.ARTIST
                browseId.startsWith("MPRE") || browseId.startsWith("OLAK") -> YtMusicItemType.ALBUM
                else -> YtMusicItemType.PLAYLIST
            }
            else -> return null
        }

        // Trailing duration column fallback
        if (durationText.isBlank()) {
            row.arr("fixedColumns")?.getOrNull(0)?.objOrNull()
                ?.obj("musicResponsiveListItemFixedColumnRenderer")
                ?.readText("text")?.takeIf { it.contains(":") }
                ?.let { durationText = it }
        }

        return YtMusicItem(
            id = id,
            type = type,
            title = title,
            subtitle = subtitle,
            artistName = artistName,
            artistId = artistId,
            albumName = albumName,
            albumId = albumId,
            artworkUrl = row.bestThumbUrl("thumbnail"),
            durationSeconds = parseDurationSeconds(durationText),
            durationText = durationText,
        )
    }
}
