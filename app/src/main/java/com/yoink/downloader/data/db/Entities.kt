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
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val parsedStatus: DownloadStatus
        get() = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED)
}

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mediaKind: String, // VIDEO or AUDIO
    val maxHeight: Int?, // null = best available
    val container: String, // mp4, mkv, webm, m4a, mp3, opus, wav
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
