package com.yoink.downloader.playback

import com.yoink.downloader.data.db.DownloadEntity
import com.yoink.downloader.data.db.QueueItemEntity
import com.yoink.downloader.innertube.YtMusicItem
import com.yoink.downloader.innertube.YtMusicItemType
import com.yoink.downloader.innertube.YtVideo

enum class MediaSourceType { LOCAL, YOUTUBE_VIDEO, YOUTUBE_MUSIC }

/**
 * Unified playback item supporting offline local downloads AND online YouTube / YouTube Music streams
 * inside the single persistent Media3 YoinkPlaybackService.
 */
data class PlaybackMediaItem(
    val id: String,
    val sourceType: MediaSourceType,
    val title: String,
    val subtitle: String, // artist or channel
    val artworkUrl: String?,
    val durationSeconds: Int,
    val localPath: String? = null,
    val videoId: String? = null,
    val container: String = "",
    val isVideo: Boolean = false,
    val isFavorite: Boolean = false,
    val lastPositionMs: Long = 0L,
    val sourceUrl: String = "",
    val localEntity: DownloadEntity? = null,
) {
    val isOnline: Boolean get() = sourceType != MediaSourceType.LOCAL
    val watchUrl: String
        get() = sourceUrl.ifBlank {
            when {
                !videoId.isNullOrBlank() && sourceType == MediaSourceType.YOUTUBE_MUSIC ->
                    "https://music.youtube.com/watch?v=$videoId"
                !videoId.isNullOrBlank() ->
                    "https://www.youtube.com/watch?v=$videoId"
                else -> localEntity?.url.orEmpty()
            }
        }

    fun toQueueEntity(position: Int, isCurrent: Boolean, savedPosMs: Long): QueueItemEntity =
        QueueItemEntity(
            position = position,
            mediaId = id,
            sourceType = sourceType.name,
            title = title,
            subtitle = subtitle,
            artworkUrl = artworkUrl,
            durationSeconds = durationSeconds,
            localPath = localPath,
            videoId = videoId,
            container = container,
            isCurrent = isCurrent,
            savedPositionMs = savedPosMs,
        )

    companion object {
        fun fromDownload(entity: DownloadEntity): PlaybackMediaItem = PlaybackMediaItem(
            id = entity.id,
            sourceType = MediaSourceType.LOCAL,
            title = entity.title,
            subtitle = entity.creator,
            artworkUrl = entity.thumbnailUrl,
            durationSeconds = entity.durationSeconds,
            localPath = entity.filePath,
            videoId = extractVideoId(entity.url),
            container = entity.container,
            isVideo = entity.mediaKind == "VIDEO",
            isFavorite = entity.isFavorite,
            lastPositionMs = entity.lastPositionMs,
            sourceUrl = entity.url,
            localEntity = entity,
        )

        fun fromYtVideo(video: YtVideo): PlaybackMediaItem = PlaybackMediaItem(
            id = "yt_${video.id}",
            sourceType = MediaSourceType.YOUTUBE_VIDEO,
            title = video.title,
            subtitle = video.channelName,
            artworkUrl = video.thumbnailUrl,
            durationSeconds = video.durationSeconds,
            videoId = video.id,
            container = "MP4",
            isVideo = true,
            sourceUrl = video.watchUrl,
        )

        fun fromYtMusic(item: YtMusicItem): PlaybackMediaItem = PlaybackMediaItem(
            id = "ytm_${item.id}",
            sourceType = MediaSourceType.YOUTUBE_MUSIC,
            title = item.title,
            subtitle = item.artistName.ifBlank { item.subtitle },
            artworkUrl = item.artworkUrl,
            durationSeconds = item.durationSeconds,
            videoId = item.id,
            container = "M4A",
            isVideo = item.type == YtMusicItemType.VIDEO,
            sourceUrl = item.watchUrl,
        )

        fun fromQueueEntity(q: QueueItemEntity): PlaybackMediaItem {
            val type = runCatching { MediaSourceType.valueOf(q.sourceType) }.getOrDefault(MediaSourceType.LOCAL)
            return PlaybackMediaItem(
                id = q.mediaId,
                sourceType = type,
                title = q.title,
                subtitle = q.subtitle,
                artworkUrl = q.artworkUrl,
                durationSeconds = q.durationSeconds,
                localPath = q.localPath,
                videoId = q.videoId,
                container = q.container,
                isVideo = type == MediaSourceType.YOUTUBE_VIDEO ||
                    (type == MediaSourceType.LOCAL && q.container.lowercase() in setOf("mp4", "mkv", "webm")),
                lastPositionMs = q.savedPositionMs,
            )
        }

        private fun extractVideoId(url: String): String? {
            Regex("""[?&]v=([a-zA-Z0-9_-]{11})""").find(url)?.let { return it.groupValues[1] }
            Regex("""youtu\.be/([a-zA-Z0-9_-]{11})""").find(url)?.let { return it.groupValues[1] }
            return null
        }
    }
}
