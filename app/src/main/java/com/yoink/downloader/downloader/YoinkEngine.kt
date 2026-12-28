package com.yoink.downloader.downloader

import android.content.Context
import android.util.Log
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yoink.downloader.core.CommandValidator
import com.yoink.downloader.core.FormatRecommender
import com.yoink.downloader.core.Formatters
import com.yoink.downloader.core.MediaPreview
import com.yoink.downloader.core.PlaylistItemPreview
import com.yoink.downloader.core.UrlUtils
import com.yoink.downloader.core.YtDlpInfoPayload
import com.yoink.downloader.data.db.DownloadEntity
import com.yoink.downloader.data.settings.YoinkSettings
import com.yoink.downloader.storage.StorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.math.roundToInt

private const val TAG = "YoinkEngine"

data class EngineHealth(
    val initialized: Boolean = false,
    val ytDlpReady: Boolean = false,
    val ffmpegReady: Boolean = false,
    val aria2cReady: Boolean = false,
    val ytDlpVersion: String = "Checking...",
    val error: String? = null,
    val updating: Boolean = false,
)

class YoinkEngine(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val updateMutex = Mutex()

    private val _health = MutableStateFlow(EngineHealth())
    val health: StateFlow<EngineHealth> = _health.asStateFlow()

    suspend fun initialize() = withContext(Dispatchers.IO) {
        var ytReady = false
        var ffReady = false
        var ariaReady = false
        var errMsg: String? = null

        try {
            YoutubeDL.init(context)
            ytReady = true
        } catch (e: Exception) {
            Log.e(TAG, "YoutubeDL init failed", e)
            errMsg = e.localizedMessage ?: "Failed to initialize yt-dlp"
        }

        try {
            FFmpeg.init(context)
            ffReady = true
        } catch (e: Exception) {
            Log.w(TAG, "FFmpeg init failed", e)
        }

        try {
            Aria2c.init(context)
            ariaReady = true
        } catch (e: Exception) {
            Log.w(TAG, "Aria2c init failed", e)
        }

        val version = if (ytReady) {
            runCatching { YoutubeDL.getInstance().version(context) }.getOrNull().orEmpty().ifBlank { "Unknown" }
        } else {
            "Unavailable"
        }

        _health.value = EngineHealth(
            initialized = true,
            ytDlpReady = ytReady,
            ffmpegReady = ffReady,
            aria2cReady = ariaReady,
            ytDlpVersion = version,
            error = errMsg,
        )
    }

    suspend fun updateYtDlp(nightly: Boolean): Result<String> = withContext(Dispatchers.IO) {
        updateMutex.withLock {
            _health.value = _health.value.copy(updating = true, error = null)
            try {
                val channel = if (nightly) YoutubeDL.UpdateChannel.NIGHTLY else YoutubeDL.UpdateChannel.STABLE
                val status = YoutubeDL.getInstance().updateYoutubeDL(context, channel)
                val newVersion = YoutubeDL.getInstance().version(context).orEmpty().ifBlank { _health.value.ytDlpVersion }
                _health.value = _health.value.copy(updating = false, ytDlpVersion = newVersion, ytDlpReady = true)
                val message = when (status) {
                    YoutubeDL.UpdateStatus.DONE -> "Updated yt-dlp to $newVersion"
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Already up to date ($newVersion)"
                    else -> "Update check finished ($newVersion)"
                }
                Result.success(message)
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to update yt-dlp"
                _health.value = _health.value.copy(updating = false, error = msg)
                Result.failure(e)
            }
        }
    }

    private fun isYouTubeUrl(url: String): Boolean =
        url.contains("youtube.com", ignoreCase = true) || url.contains("youtu.be", ignoreCase = true)

    private fun isRecoverableExtractorError(err: Throwable): Boolean {
        val lower = (err.message ?: err.localizedMessage ?: "").lowercase()
        return lower.contains("please sign in") ||
            lower.contains("not a bot") ||
            lower.contains("http error 400") ||
            lower.contains("http error 403") ||
            lower.contains("signature") ||
            lower.contains("nsig") ||
            lower.contains("player response")
    }

    private fun runPreviewRequest(url: String, useFallbackClient: Boolean): YtDlpInfoPayload {
        val request = YoutubeDLRequest(url).apply {
            addOption("--dump-single-json")
            addOption("--flat-playlist")
            addOption("--no-warnings")
            addOption("--socket-timeout", "15")
            addOption("-R", "2")
            if (useFallbackClient) {
                addOption("-4")
                if (isYouTubeUrl(url)) {
                    addOption("--extractor-args", "youtube:player_client=web_safari,android_vr,mweb")
                }
            }
        }
        val tag = if (useFallbackClient) "preview-fb-${url.hashCode()}" else "preview-${url.hashCode()}"
        val response = YoutubeDL.getInstance().execute(request, tag, null)
        return json.decodeFromString<YtDlpInfoPayload>(response.out)
    }

    suspend fun fetchPreview(rawUrl: String, settings: YoinkSettings): Result<MediaPreview> =
        withContext(Dispatchers.IO) {
            if (!_health.value.ytDlpReady) {
                return@withContext Result.failure(
                    IllegalStateException("Download engine is still starting up. Please try again in a moment.")
                )
            }
            val url = UrlUtils.normalizeUrl(rawUrl)
            val attempt = runCatching { runPreviewRequest(url, useFallbackClient = false) }
            val resolved = if (attempt.isFailure && isRecoverableExtractorError(attempt.exceptionOrNull()!!)) {
                // Retry once over IPv4 with alternate non-auth public player client chain
                runCatching { runPreviewRequest(url, useFallbackClient = true) }
            } else {
                attempt
            }

            resolved.mapCatching { payload ->
                val platform = payload.extractorKey?.takeIf { it.isNotBlank() } ?: UrlUtils.detectPlatform(url)
                val thumb = payload.thumbnail?.toHttps()
                    ?: payload.thumbnails?.maxByOrNull { (it.width ?: 0) * (it.height ?: 0) }?.url?.toHttps()
                    ?: payload.entries?.firstOrNull()?.thumbnails?.lastOrNull()?.url?.toHttps()

                val choices = FormatRecommender.buildChoices(
                    formats = payload.formats.orEmpty(),
                    preferredContainer = settings.defaultVideoContainer,
                    preferredAudio = settings.defaultAudioFormat,
                )

                val playlistItems = if (payload.isPlaylist) {
                    payload.entries.orEmpty().mapIndexedNotNull { idx, entry ->
                        val entryUrl = entry.url?.let {
                            if (it.startsWith("http", true)) it
                            else if (platform.contains("Youtube", true) && !entry.id.isNullOrBlank()) {
                                "https://www.youtube.com/watch?v=${entry.id}"
                            } else {
                                null
                            }
                        } ?: return@mapIndexedNotNull null
                        PlaylistItemPreview(
                            id = entry.id ?: "$idx",
                            url = entryUrl,
                            title = entry.title ?: "Item ${idx + 1}",
                            creator = entry.uploader ?: entry.channel ?: payload.uploader ?: payload.channel ?: "",
                            durationSeconds = entry.duration?.roundToInt() ?: 0,
                            thumbnailUrl = entry.thumbnails?.lastOrNull()?.url?.toHttps(),
                        )
                    }
                } else {
                    emptyList()
                }

                val subLangs = payload.subtitles?.keys?.sorted().orEmpty()
                MediaPreview(
                    url = payload.webpageUrl?.takeIf { it.isNotBlank() } ?: url,
                    title = payload.title?.takeIf { it.isNotBlank() } ?: UrlUtils.detectPlatform(url),
                    creator = payload.uploader ?: payload.channel ?: platform,
                    platform = platform,
                    durationSeconds = payload.duration?.roundToInt() ?: 0,
                    thumbnailUrl = thumb,
                    isPlaylist = payload.isPlaylist && playlistItems.isNotEmpty(),
                    playlistEntries = playlistItems,
                    choices = choices,
                    subtitleLanguages = subLangs,
                    hasAutoCaptions = !payload.automaticCaptions.isNullOrEmpty(),
                )
            }
        }

    suspend fun download(
        entity: DownloadEntity,
        outputDir: File,
        onProgress: (progress: Float, etaSeconds: Long?, line: String) -> Unit,
    ): Result<Pair<String?, Long?>> = withContext(Dispatchers.IO) {
        if (!_health.value.ytDlpReady) {
            return@withContext Result.failure(IllegalStateException("yt-dlp engine is not ready."))
        }

        if (!outputDir.exists()) outputDir.mkdirs()
        val template = Formatters.sanitizeTemplate(entity.filenameTemplate)
        val outputTemplate = File(outputDir, template).absolutePath
        val workDir = StorageHelper.getTempWorkDir(context)

        runCatching {
            fun buildRequest(useFallback: Boolean) = YoutubeDLRequest(entity.url).apply {
                addOption("--no-playlist")
                addOption("--no-warnings")
                addOption("--newline")
                addOption("--continue")
                addOption("--paths", "temp:${workDir.absolutePath}")
                addOption("-o", outputTemplate)
                addOption("--print", "after_move:filepath")

                if (useFallback) {
                    addOption("-4")
                    if (isYouTubeUrl(entity.url)) {
                        addOption("--extractor-args", "youtube:player_client=web_safari,android_vr,mweb")
                    }
                }

                if (entity.mediaKind == "AUDIO") {
                    addOption("-x")
                    addOption("--audio-format", entity.container.lowercase())
                    if (entity.container.equals("mp3", true) || entity.container.equals("opus", true)) {
                        addOption("--audio-quality", "192K")
                    }
                    addOption("-f", entity.selector.ifBlank { "bestaudio/best" })
                } else {
                    addOption("-f", entity.selector.ifBlank { "bestvideo+bestaudio/best" })
                    addOption("--merge-output-format", entity.container.lowercase())
                }

                if (entity.embedMetadata && _health.value.ffmpegReady) {
                    addOption("--embed-metadata")
                }
                if (entity.embedThumbnail && _health.value.ffmpegReady &&
                    !entity.container.equals("wav", true)
                ) {
                    addOption("--embed-thumbnail")
                    addOption("--convert-thumbnails", "jpg")
                }
                if (entity.embedSubtitles && entity.mediaKind == "VIDEO" && _health.value.ffmpegReady) {
                    addOption("--write-subs")
                    if (entity.autoCaptions) addOption("--write-auto-subs")
                    addOption("--sub-langs", "${entity.subtitleLang.ifBlank { "en" }}.*")
                    addOption("--embed-subs")
                }
                if (!useFallback && entity.useAria2c && _health.value.aria2cReady) {
                    addOption("--downloader", "libaria2c.so")
                    addOption("--downloader-args", "aria2c:'-x 8 -k 2M'")
                }

                if (entity.customArgs.isNotBlank()) {
                    when (val check = CommandValidator.validateAndTokenize(entity.customArgs)) {
                        is CommandValidator.ValidationResult.Valid -> {
                            check.tokens.forEach { addOption(it) }
                        }
                        is CommandValidator.ValidationResult.Invalid -> {
                            throw IllegalArgumentException(check.reason)
                        }
                    }
                }
            }

            val callback: (Float, Long, String) -> Unit = { pct, eta, line ->
                val normalized = (pct / 100f).coerceIn(0f, 1f)
                onProgress(normalized, eta.takeIf { it > 0 }, line)
            }

            val response = try {
                YoutubeDL.getInstance().execute(buildRequest(false), entity.id, callback)
            } catch (err: Throwable) {
                if (err is YoutubeDL.CanceledException || !isRecoverableExtractorError(err)) {
                    throw err
                }
                YoutubeDL.getInstance().execute(buildRequest(true), entity.id, callback)
            }

            val movedPath = response.out
                .lineSequence()
                .map { it.trim() }
                .lastOrNull { it.startsWith("/") && File(it).exists() }

            if (movedPath != null) {
                StorageHelper.scanMediaFile(context, movedPath)
                movedPath to File(movedPath).length()
            } else {
                null to null
            }
        }
    }

    fun cancel(taskId: String): Boolean = runCatching {
        YoutubeDL.destroyProcessById(taskId)
    }.getOrDefault(false)

    private fun String.toHttps(): String =
        if (startsWith("http://")) replaceFirst("http://", "https://") else this
}
