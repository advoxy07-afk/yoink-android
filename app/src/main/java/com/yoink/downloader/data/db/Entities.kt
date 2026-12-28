package com.yoink.downloader.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.yoink.downloader.core.DownloadStatus

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val creator: String,
    val platform: String,
    val thumbnailUrl: String?,
    val durationSeconds: Int,
    val mediaKind: String, // VIDEO or AUDIO
    val formatLabel: String,
    val container: String,
    val selector: String,
    val status: String, // DownloadStatus.name
    val progress: Float = 0f,
    val statusLine: String = "",
    val etaSeconds: Long? = null,
    val estimatedBytes: Long? = null,
    val fileSizeBytes: Long? = null,
    val filePath: String? = null,
    val errorMessage: String? = null,
    val isFavorite: Boolean = false,
    val embedMetadata: Boolean = true,
    val embedThumbnail: Boolean = true,
    val embedSubtitles: Boolean = false,
    val subtitleLang: String = "en",
    val autoCaptions: Boolean = false,
    val useAria2c: Boolean = false,
    val filenameTemplate: String = "%(title).180B.%(ext)s",
    val customArgs: String = "",
    val lastPositionMs: Long = 0L,
    val lastPlayedAt: Long? = null,
    val playCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val parsedStatus: DownloadStatus
        get() = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED)

    val isReelOrShort: Boolean
        get() {
            val lower = "${platform.lowercase()} ${url.lowercase()}"
            return lower.contains("reel") || lower.contains("short")
        }
}

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mediaKind: String,
    val maxHeight: Int?,
    val container: String,
    val embedMetadata: Boolean = true,
    val embedThumbnail: Boolean = true,
    val embedSubtitles: Boolean = false,
    val isBuiltIn: Boolean = false,
)

@Entity(tableName = "command_templates")
data class CommandTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val args: String,
    val description: String,
    val isBuiltIn: Boolean = false,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val coverArtworkUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "downloadId"],
)
data class PlaylistItemEntity(
    val playlistId: Long,
    val downloadId: String,
    val position: Int = 0,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val downloadId: String,
    val syncedLrc: String? = null,
    val plainText: String? = null,
    val source: String = "manual", // embedded, sidecar, imported, lrclib, manual
    val offsetMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis(),
)
