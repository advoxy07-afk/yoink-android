package com.yoink.downloader.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class MediaKind { VIDEO, AUDIO }

enum class AudioFormat(val ext: String, val label: String, val ytDlpArg: String) {
    M4A("m4a", "M4A (Original)", "m4a"),
    MP3("mp3", "MP3", "mp3"),
    OPUS("opus", "OPUS", "opus"),
    WAV("wav", "WAV (Lossless)", "wav"),
}

enum class VideoContainer(val ext: String, val label: String) {
    MP4("mp4", "MP4"),
    MKV("mkv", "MKV"),
    WEBM("webm", "WebM"),
}

enum class DownloadStatus {
    QUEUED,
    FETCHING,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELED,
}

enum class RecommendationKind(val badge: String, val subtitle: String) {
    RECOMMENDED("RECOMMENDED", "Best balance of quality and file size"),
    BEST_QUALITY("BEST QUALITY", "Highest available resolution"),
    SMALLEST("SMALLEST FILE", "Compact download, saves storage"),
    AUDIO_ONLY("AUDIO ONLY", "Audio track only, fast download"),
    CUSTOM("CUSTOM", "Exact format picked by you"),
}

@Serializable
data class YtDlpFormat(
    @SerialName("format_id") val formatId: String = "",
    val ext: String? = null,
    val vcodec: String? = null,
    val acodec: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val fps: Double? = null,
    val tbr: Double? = null,
    val abr: Double? = null,
    val filesize: Long? = null,
    @SerialName("filesize_approx") val filesizeApprox: Long? = null,
    @SerialName("format_note") val formatNote: String? = null,
) {
    val hasVideo: Boolean get() = !vcodec.isNullOrBlank() && vcodec != "none"
    val hasAudio: Boolean get() = !acodec.isNullOrBlank() && acodec != "none"
    val estimatedBytes: Long? get() = filesize?.takeIf { it > 0 } ?: filesizeApprox?.takeIf { it > 0 }
}

@Serializable
data class YtDlpThumbnail(
    val url: String = "",
    val width: Int? = null,
    val height: Int? = null,
)

@Serializable
data class YtDlpPlaylistEntry(
    val id: String? = null,
    val url: String? = null,
    val title: String? = null,
    val duration: Double? = null,
    val uploader: String? = null,
    val channel: String? = null,
    val thumbnails: List<YtDlpThumbnail>? = null,
)

@Serializable
data class YtDlpSubtitleTrack(
    val ext: String? = null,
    val name: String? = null,
)

@Serializable
data class YtDlpInfoPayload(
    @SerialName("_type") val type: String? = null,
    val id: String? = null,
    val title: String? = null,
    val uploader: String? = null,
    val channel: String? = null,
    @SerialName("extractor_key") val extractorKey: String? = null,
    @SerialName("webpage_url") val webpageUrl: String? = null,
    @SerialName("original_url") val originalUrl: String? = null,
    val duration: Double? = null,
    val thumbnail: String? = null,
    val thumbnails: List<YtDlpThumbnail>? = null,
    val formats: List<YtDlpFormat>? = null,
    val entries: List<YtDlpPlaylistEntry>? = null,
    val subtitles: Map<String, List<YtDlpSubtitleTrack>>? = null,
    @SerialName("automatic_captions") val automaticCaptions: Map<String, List<YtDlpSubtitleTrack>>? = null,
) {
    val isPlaylist: Boolean get() = type == "playlist" && !entries.isNullOrEmpty()
}

data class FormatChoice(
    val id: String,
    val label: String,
    val detail: String,
    val kind: MediaKind,
    val selector: String,
    val container: String,
    val height: Int? = null,
    val estimatedBytes: Long? = null,
    val recommendation: RecommendationKind = RecommendationKind.CUSTOM,
    val audioFormat: AudioFormat = AudioFormat.M4A,
    val audioBitrateKbps: Int = 192,
)

data class MediaPreview(
    val url: String,
    val title: String,
    val creator: String,
    val platform: String,
    val durationSeconds: Int,
    val thumbnailUrl: String?,
    val isPlaylist: Boolean,
    val playlistEntries: List<PlaylistItemPreview>,
    val choices: List<FormatChoice>,
    val subtitleLanguages: List<String>,
    val hasAutoCaptions: Boolean,
)

data class PlaylistItemPreview(
    val id: String,
    val url: String,
    val title: String,
    val creator: String,
    val durationSeconds: Int,
    val thumbnailUrl: String?,
)

data class DownloadRequestSpec(
    val url: String,
    val title: String,
    val creator: String,
    val platform: String,
    val thumbnailUrl: String?,
    val durationSeconds: Int,
    val choice: FormatChoice,
    val embedMetadata: Boolean = true,
    val embedThumbnail: Boolean = true,
    val embedSubtitles: Boolean = false,
    val subtitleLang: String = "en",
    val autoCaptions: Boolean = false,
    val useAria2c: Boolean = false,
    val filenameTemplate: String = "%(title).180B.%(ext)s",
    val customArgs: String = "",
)
