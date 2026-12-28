package com.yoink.downloader.playback

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.yoink.downloader.data.db.DownloadDao
import com.yoink.downloader.data.db.DownloadEntity
import com.yoink.downloader.data.db.QueueDao
import com.yoink.downloader.data.db.SavedMediaDao
import com.yoink.downloader.data.db.SavedMediaEntity
import com.yoink.downloader.innertube.SponsorBlockClient
import com.yoink.downloader.innertube.SponsorSegment
import com.yoink.downloader.innertube.YouTubeInnerTubeService
import com.yoink.downloader.innertube.YouTubeMusicService
import com.yoink.downloader.innertube.YtChapter
import com.yoink.downloader.innertube.YtMusicItem
import com.yoink.downloader.innertube.YtStreamFormat
import com.yoink.downloader.innertube.YtVideo
import com.yoink.downloader.innertube.YtVideoDetails
import com.yoink.downloader.storage.StorageHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackUiState(
    val connected: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isResolvingStream: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val currentMedia: PlaybackMediaItem? = null,
    val mediaQueue: List<PlaybackMediaItem> = emptyList(),
    val currentIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val artworkAccentColor: Color = Color(0xFFA78BFA),
    val meshColors: List<Color> = listOf(
        Color(0xFF3A1C71),
        Color(0xFF6B4EFF),
        Color(0xFF2B5876),
        Color(0xFF1F1638),
    ),
    val audioSpecLine: String = "",
    val errorMessage: String? = null,
    // Online video & Flow features
    val activeVideoDetails: YtVideoDetails? = null,
    val selectedQualityHeight: Int? = null,
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val sponsorSkipToast: String? = null,
    val sponsorBlockEnabled: Boolean = true,
    val autoplayEnabled: Boolean = true,
    val enhancements: AudioEnhancementState = AudioEnhancementState(),
) {
    val hasMedia: Boolean get() = currentMedia != null
    val isVideo: Boolean get() = currentMedia?.isVideo == true
    val chapters: List<YtChapter> get() = activeVideoDetails?.chapters.orEmpty()
    val relatedVideos: List<YtVideo> get() = activeVideoDetails?.relatedVideos.orEmpty()
    val availableQualities: List<Int> get() = activeVideoDetails?.availableHeights.orEmpty()
    val currentItem: DownloadEntity?
        get() = currentMedia?.localEntity ?: currentMedia?.let { m ->
            // Lightweight view adapter for existing local UI components
            DownloadEntity(
                id = m.id,
                url = m.watchUrl,
                title = m.title,
                creator = m.subtitle,
                platform = when (m.sourceType) {
                    MediaSourceType.YOUTUBE_MUSIC -> "YouTube Music"
                    MediaSourceType.YOUTUBE_VIDEO -> "YouTube"
                    MediaSourceType.LOCAL -> "Local"
                },
                thumbnailUrl = m.artworkUrl,
                durationSeconds = m.durationSeconds,
                mediaKind = if (m.isVideo) "VIDEO" else "AUDIO",
                formatLabel = if (m.isOnline) "Stream" else m.container,
                container = m.container,
                selector = "",
                status = "COMPLETED",
                filePath = m.localPath,
                isFavorite = m.isFavorite,
                lastPositionMs = m.lastPositionMs,
            )
        }
    val queue: List<DownloadEntity>
        get() = mediaQueue.map { m ->
            m.localEntity ?: DownloadEntity(
                id = m.id,
                url = m.watchUrl,
                title = m.title,
                creator = m.subtitle,
                platform = when (m.sourceType) {
                    MediaSourceType.YOUTUBE_MUSIC -> "YouTube Music"
                    MediaSourceType.YOUTUBE_VIDEO -> "YouTube"
                    MediaSourceType.LOCAL -> "Local"
                },
                thumbnailUrl = m.artworkUrl,
                durationSeconds = m.durationSeconds,
                mediaKind = if (m.isVideo) "VIDEO" else "AUDIO",
                formatLabel = if (m.isOnline) "Stream" else m.container,
                container = m.container,
                selector = "",
                status = "COMPLETED",
                filePath = m.localPath,
                isFavorite = m.isFavorite,
                lastPositionMs = m.lastPositionMs,
            )
        }
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Single lifecycle-aware controller connected to YoinkPlaybackService via Media3 MediaController.
 * Plays offline downloaded media AND online YouTube / YouTube Music streams continuously.
 */
class YoinkPlaybackController(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val queueDao: QueueDao? = null,
    private val savedMediaDao: SavedMediaDao? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val imageLoader = ImageLoader(context)

    private var mediaController: MediaController? = null
    private var positionPollJob: Job? = null
    private var streamResolveJob: Job? = null
    private var autoplayJob: Job? = null
    private var lastSavedPosMs = 0L
    private var skippedSegmentStarts = mutableSetOf<Long>()
    private var restoredQueueOnce = false

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    val controller: MediaController? get() = mediaController

    fun connect() {
        if (mediaController != null) return
        val sessionToken = SessionToken(context, ComponentName(context, YoinkPlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { ctrl ->
                    mediaController = ctrl
                    ctrl.addListener(playerListener)
                    _state.update {
                        it.copy(
                            connected = true,
                            isPlaying = ctrl.isPlaying,
                            shuffleEnabled = ctrl.shuffleModeEnabled,
                            repeatMode = ctrl.repeatMode,
                            playbackSpeed = ctrl.playbackParameters.speed,
                        )
                    }
                    startPositionTicker()
                    if (!restoredQueueOnce && ctrl.mediaItemCount == 0) {
                        restoredQueueOnce = true
                        restorePersistedQueue()
                    }
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private fun restorePersistedQueue() {
        val dao = queueDao ?: return
        scope.launch(Dispatchers.IO) {
            val saved = dao.getAll()
            if (saved.isEmpty()) return@launch
            val items = saved.map { PlaybackMediaItem.fromQueueEntity(it) }
            val currentIdx = saved.indexOfFirst { it.isCurrent }.coerceAtLeast(0)
            val current = items.getOrNull(currentIdx) ?: return@launch
            _state.update {
                it.copy(
                    mediaQueue = items,
                    currentMedia = current,
                    currentIndex = currentIdx,
                    positionMs = current.lastPositionMs,
                )
            }
            extractArtworkColor(current.artworkUrl)
        }
    }

    private fun persistQueueSnapshot() {
        val dao = queueDao ?: return
        val snap = _state.value
        val items = snap.mediaQueue
        val idx = snap.currentIndex
        val pos = snap.positionMs
        scope.launch(Dispatchers.IO) {
            if (items.isEmpty()) {
                dao.clear()
            } else {
                dao.replaceAll(
                    items.take(80).mapIndexed { i, m ->
                        m.toQueueEntity(position = i, isCurrent = i == idx, savedPosMs = if (i == idx) pos else m.lastPositionMs)
                    }
                )
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) {
                persistCurrentPosition()
                persistQueueSnapshot()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val ctrl = mediaController ?: return
            val dur = ctrl.duration.coerceAtLeast(0L)
            _state.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = if (dur > 0L) dur else it.durationMs,
                    positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                )
            }
            if (playbackState == Player.STATE_ENDED) {
                persistCurrentPosition()
                // Advance cleanly inside mixed local/online queue
                val s = _state.value
                if (s.repeatMode != Player.REPEAT_MODE_ONE && s.currentIndex in 0 until s.mediaQueue.lastIndex) {
                    playMediaAtIndex(s.currentIndex + 1)
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId ?: return
            val s = _state.value
            val nextIdx = s.mediaQueue.indexOfFirst { it.id == id }
            if (nextIdx >= 0 && nextIdx != s.currentIndex) {
                val target = s.mediaQueue[nextIdx]
                _state.update {
                    it.copy(
                        currentMedia = target,
                        currentIndex = nextIdx,
                        errorMessage = null,
                    )
                }
                onTrackActivated(target)
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val cur = _state.value.currentMedia
            if (cur?.isOnline == true && !cur.videoId.isNullOrBlank()) {
                _state.update { it.copy(errorMessage = "Stream error — tap retry or download offline.") }
            } else {
                _state.update {
                    it.copy(
                        isPlaying = false,
                        errorMessage = error.localizedMessage ?: "Playback failed for this file.",
                    )
                }
            }
        }
    }

    private fun startPositionTicker() {
        positionPollJob?.cancel()
        positionPollJob = scope.launch {
            while (isActive) {
                val ctrl = mediaController
                val snap = _state.value
                if (ctrl != null && ctrl.mediaItemCount > 0) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.coerceAtLeast(0L)
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = if (dur > 0L) dur else it.durationMs,
                            isPlaying = ctrl.isPlaying,
                        )
                    }
                    // SponsorBlock auto-skip check for online videos
                    if (snap.sponsorBlockEnabled && snap.isVideo && snap.sponsorSegments.isNotEmpty() && ctrl.isPlaying) {
                        snap.sponsorSegments.firstOrNull { seg ->
                            seg.startMs !in skippedSegmentStarts && pos in seg.startMs until (seg.endMs - 500L)
                        }?.let { seg ->
                            skippedSegmentStarts.add(seg.startMs)
                            ctrl.seekTo(seg.endMs)
                            val label = seg.category.replaceFirstChar { it.uppercase() }
                            _state.update { it.copy(sponsorSkipToast = "Skipped $label segment") }
                            scope.launch {
                                delay(2_400L)
                                _state.update { it.copy(sponsorSkipToast = null) }
                            }
                        }
                    }
                    if (ctrl.isPlaying && kotlin.math.abs(pos - lastSavedPosMs) > 5_000L) {
                        persistCurrentPosition()
                    }
                }
                delay(250L)
            }
        }
    }

    private fun persistCurrentPosition() {
        val current = _state.value.currentMedia ?: return
        val pos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: return
        lastSavedPosMs = pos
        scope.launch(Dispatchers.IO) {
            if (current.sourceType == MediaSourceType.LOCAL) {
                downloadDao.updatePlaybackPosition(current.id, pos)
            } else {
                savedMediaDao?.updatePlaybackPosition(current.id, pos)
            }
        }
    }

    private fun onTrackActivated(item: PlaybackMediaItem) {
        skippedSegmentStarts.clear()
        extractArtworkColor(item.artworkUrl)
        if (item.sourceType == MediaSourceType.LOCAL) {
            scope.launch(Dispatchers.IO) { downloadDao.incrementPlayCount(item.id) }
            item.localEntity?.let { extractAudioSpec(it) }
            _state.update { it.copy(activeVideoDetails = null, sponsorSegments = emptyList()) }
        } else {
            scope.launch(Dispatchers.IO) {
                val existing = savedMediaDao?.getById(item.id)
                savedMediaDao?.upsert(
                    SavedMediaEntity(
                        id = item.id,
                        itemType = if (item.sourceType == MediaSourceType.YOUTUBE_MUSIC) "TRACK" else "VIDEO",
                        title = item.title,
                        subtitle = item.subtitle,
                        artworkUrl = item.artworkUrl,
                        durationSeconds = item.durationSeconds,
                        isFavorite = existing?.isFavorite ?: false,
                        lastPositionMs = item.lastPositionMs,
                        lastPlayedAt = System.currentTimeMillis(),
                        savedAt = existing?.savedAt ?: System.currentTimeMillis(),
                    )
                )
            }
            _state.update {
                it.copy(audioSpecLine = if (item.sourceType == MediaSourceType.YOUTUBE_MUSIC) "YouTube Music · Stream" else "YouTube · Stream")
            }
            // Autoplay radio expansion when playing near end of YouTube Music queue
            val s = _state.value
            if (s.autoplayEnabled && item.sourceType == MediaSourceType.YOUTUBE_MUSIC &&
                !item.videoId.isNullOrBlank() && s.mediaQueue.size - s.currentIndex <= 2
            ) {
                fetchAutoplayAdditions(item.videoId)
            }
        }
        persistQueueSnapshot()
    }

    private fun fetchAutoplayAdditions(videoId: String) {
        autoplayJob?.cancel()
        autoplayJob = scope.launch(Dispatchers.IO) {
            val radio = YouTubeMusicService.getRadioQueue(videoId).getOrNull().orEmpty()
            if (radio.isEmpty()) return@launch
            _state.update { st ->
                val existingIds = st.mediaQueue.map { it.id }.toSet()
                val additions = radio
                    .map { PlaybackMediaItem.fromYtMusic(it) }
                    .filter { it.id !in existingIds }
                    .take(10)
                st.copy(mediaQueue = st.mediaQueue + additions)
            }
        }
    }

    private fun toLocalMediaItem(entity: DownloadEntity, externalSubUri: Uri? = null): MediaItem? {
        val path = entity.filePath ?: return null
        if (!StorageHelper.mediaExists(context, path)) return null
        val mediaUri = if (path.startsWith("content://")) Uri.parse(path) else Uri.fromFile(File(path))

        val metadata = MediaMetadata.Builder()
            .setTitle(entity.title)
            .setArtist(entity.creator)
            .setArtworkUri(entity.thumbnailUrl?.let { Uri.parse(it) })
            .build()

        val builder = MediaItem.Builder()
            .setMediaId(entity.id)
            .setUri(mediaUri)
            .setMediaMetadata(metadata)

        if (externalSubUri != null) {
            val mime = if (externalSubUri.toString().endsWith(".vtt", true)) {
                MimeTypes.TEXT_VTT
            } else {
                MimeTypes.APPLICATION_SUBRIP
            }
            val subConfig = MediaItem.SubtitleConfiguration.Builder(externalSubUri)
                .setMimeType(mime)
                .setLanguage("en")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            builder.setSubtitleConfigurations(listOf(subConfig))
        }
        return builder.build()
    }

    // ---------- Public Playback APIs ----------

    fun playQueue(
        items: List<DownloadEntity>,
        startIndex: Int = 0,
        resumeLastPosition: Boolean = true,
    ) {
        connect()
        val ctrl = mediaController
        val valid = items.filter { StorageHelper.mediaExists(context, it.filePath) }
        if (valid.isEmpty()) {
            _state.update { it.copy(errorMessage = "File is missing on device storage.") }
            return
        }

        val safeIndex = startIndex.coerceIn(0, valid.lastIndex)
        val target = valid[safeIndex]

        if (ctrl == null) {
            scope.launch {
                delay(250L)
                playQueue(valid, safeIndex, resumeLastPosition)
            }
            return
        }

        val mediaItems = valid.mapNotNull { toLocalMediaItem(it) }
        val startPos = if (resumeLastPosition && target.lastPositionMs > 3_000L &&
            (target.durationSeconds <= 0 || target.lastPositionMs < target.durationSeconds * 1000L - 5_000L)
        ) {
            target.lastPositionMs
        } else {
            0L
        }

        val unified = valid.map { PlaybackMediaItem.fromDownload(it) }
        ctrl.setMediaItems(mediaItems, safeIndex, startPos)
        ctrl.prepare()
        ctrl.play()

        _state.update {
            it.copy(
                currentMedia = unified[safeIndex],
                mediaQueue = unified,
                currentIndex = safeIndex,
                positionMs = startPos,
                isResolvingStream = false,
                errorMessage = null,
            )
        }
        onTrackActivated(unified[safeIndex])
    }

    /**
     * Streams a YouTube video online using Flow's multi-client InnerTube ladder
     * (VISIONOS → ANDROID_VR → TVHTML5_SIMPLY), plus chapters, related videos, and SponsorBlock!
     */
    fun playOnlineVideo(
        video: YtVideo,
        preferredHeight: Int = 720,
        audioOnly: Boolean = false,
    ) {
        connect()
        val unified = PlaybackMediaItem.fromYtVideo(video).copy(isVideo = !audioOnly)
        val queue = listOf(unified)
        _state.update {
            it.copy(
                currentMedia = unified,
                mediaQueue = queue,
                currentIndex = 0,
                positionMs = 0L,
                durationMs = video.durationSeconds * 1000L,
                isResolvingStream = true,
                isPlaying = false,
                errorMessage = null,
                activeVideoDetails = null,
                sponsorSegments = emptyList(),
            )
        }
        extractArtworkColor(video.thumbnailUrl)

        streamResolveJob?.cancel()
        streamResolveJob = scope.launch {
            // Fetch SponsorBlock segments in parallel
            launch(Dispatchers.IO) {
                val segs = SponsorBlockClient.getSkipSegments(video.id)
                _state.update { it.copy(sponsorSegments = segs) }
            }

            val result = YouTubeInnerTubeService.resolveStreams(video.id)
            result.onSuccess { details ->
                val chosenStream = pickBestStream(details.streams, preferredHeight, audioOnly)
                if (chosenStream == null) {
                    _state.update {
                        it.copy(
                            isResolvingStream = false,
                            errorMessage = "No direct stream available. Try downloading via yt-dlp!",
                            activeVideoDetails = details,
                        )
                    }
                    return@onSuccess
                }
                val ctrl = mediaController ?: run {
                    delay(250L)
                    mediaController
                } ?: return@onSuccess

                val meta = MediaMetadata.Builder()
                    .setTitle(details.video.title.ifBlank { video.title })
                    .setArtist(details.video.channelName.ifBlank { video.channelName })
                    .setArtworkUri((details.video.thumbnailUrl ?: video.thumbnailUrl)?.let { Uri.parse(it) })
                    .build()
                val mediaItem = MediaItem.Builder()
                    .setMediaId(unified.id)
                    .setUri(chosenStream.url)
                    .setMediaMetadata(meta)
                    .build()

                ctrl.setMediaItem(mediaItem)
                ctrl.prepare()
                ctrl.play()

                val updatedMedia = unified.copy(
                    title = details.video.title.ifBlank { video.title },
                    subtitle = details.video.channelName.ifBlank { video.channelName },
                    durationSeconds = details.video.durationSeconds.takeIf { it > 0 } ?: video.durationSeconds,
                )
                _state.update {
                    it.copy(
                        currentMedia = updatedMedia,
                        mediaQueue = listOf(updatedMedia),
                        isResolvingStream = false,
                        activeVideoDetails = details,
                        selectedQualityHeight = chosenStream.height.takeIf { h -> h > 0 },
                        durationMs = updatedMedia.durationSeconds * 1000L,
                        audioSpecLine = "${details.clientUsed?.clientName ?: "Stream"} · ${chosenStream.displayLabel}",
                    )
                }
                onTrackActivated(updatedMedia)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isResolvingStream = false,
                        errorMessage = err.localizedMessage ?: "Failed to load stream. Try downloading it instead.",
                    )
                }
            }
        }
    }

    /**
     * Switches resolution on the currently playing online YouTube video without losing position.
     */
    fun switchStreamQuality(height: Int) {
        val details = _state.value.activeVideoDetails ?: return
        val ctrl = mediaController ?: return
        val chosen = pickBestStream(details.streams, height, audioOnly = false) ?: return
        val pos = ctrl.currentPosition.coerceAtLeast(0L)
        val wasPlaying = ctrl.isPlaying
        val current = _state.value.currentMedia ?: return

        val meta = MediaMetadata.Builder()
            .setTitle(current.title)
            .setArtist(current.subtitle)
            .setArtworkUri(current.artworkUrl?.let { Uri.parse(it) })
            .build()
        val mediaItem = MediaItem.Builder()
            .setMediaId(current.id)
            .setUri(chosen.url)
            .setMediaMetadata(meta)
            .build()
        ctrl.setMediaItem(mediaItem, pos)
        ctrl.prepare()
        if (wasPlaying) ctrl.play()
        _state.update {
            it.copy(
                selectedQualityHeight = chosen.height.takeIf { h -> h > 0 },
                audioSpecLine = "${details.clientUsed?.clientName ?: "Stream"} · ${chosen.displayLabel}",
            )
        }
    }

    /**
     * Plays a queue of YouTube Music tracks inside the single persistent Media3 player.
     */
    fun playOnlineMusicQueue(tracks: List<YtMusicItem>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val unified = tracks.map { PlaybackMediaItem.fromYtMusic(it) }
        val safeIdx = startIndex.coerceIn(0, unified.lastIndex)
        _state.update {
            it.copy(
                mediaQueue = unified,
                currentIndex = safeIdx,
            )
        }
        playMediaAtIndex(safeIdx)
    }

    fun playMediaAtIndex(index: Int) {
        connect()
        val s = _state.value
        val target = s.mediaQueue.getOrNull(index) ?: return
        if (target.sourceType == MediaSourceType.LOCAL) {
            val entity = target.localEntity ?: return
            val ctrl = mediaController ?: return
            val mi = toLocalMediaItem(entity) ?: return
            ctrl.setMediaItem(mi)
            ctrl.prepare()
            ctrl.play()
            _state.update {
                it.copy(
                    currentMedia = target,
                    currentIndex = index,
                    isResolvingStream = false,
                    errorMessage = null,
                    positionMs = 0L,
                    durationMs = target.durationSeconds * 1000L,
                )
            }
            onTrackActivated(target)
            return
        }

        val videoId = target.videoId ?: return
        _state.update {
            it.copy(
                currentMedia = target,
                currentIndex = index,
                positionMs = 0L,
                durationMs = target.durationSeconds * 1000L,
                isResolvingStream = true,
                errorMessage = null,
            )
        }
        extractArtworkColor(target.artworkUrl)

        streamResolveJob?.cancel()
        streamResolveJob = scope.launch {
            val result = YouTubeInnerTubeService.resolveStreams(videoId)
            result.onSuccess { details ->
                val audioStream = if (target.isVideo) {
                    pickBestStream(details.streams, preferredHeight = 720, audioOnly = false)
                } else {
                    pickBestStream(details.streams, preferredHeight = 0, audioOnly = true)
                }
                if (audioStream == null) {
                    _state.update {
                        it.copy(
                            isResolvingStream = false,
                            errorMessage = "Audio stream unavailable for this track.",
                        )
                    }
                    return@onSuccess
                }
                val ctrl = mediaController ?: run {
                    delay(250L)
                    mediaController
                } ?: return@onSuccess

                val meta = MediaMetadata.Builder()
                    .setTitle(target.title)
                    .setArtist(target.subtitle)
                    .setArtworkUri(target.artworkUrl?.let { Uri.parse(it) })
                    .build()
                val mi = MediaItem.Builder()
                    .setMediaId(target.id)
                    .setUri(audioStream.url)
                    .setMediaMetadata(meta)
                    .build()
                ctrl.setMediaItem(mi)
                ctrl.prepare()
                ctrl.play()

                _state.update {
                    it.copy(
                        isResolvingStream = false,
                        durationMs = (details.video.durationSeconds.takeIf { d -> d > 0 } ?: target.durationSeconds) * 1000L,
                        audioSpecLine = "${audioStream.displayLabel} · YouTube Music",
                    )
                }
                onTrackActivated(target)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isResolvingStream = false,
                        errorMessage = err.localizedMessage ?: "Could not stream this track.",
                    )
                }
            }
        }
    }

    private fun pickBestStream(
        streams: List<YtStreamFormat>,
        preferredHeight: Int,
        audioOnly: Boolean,
    ): YtStreamFormat? {
        if (audioOnly) {
            return streams.filter { it.isAudioOnly }
                .sortedWith(
                    compareByDescending<YtStreamFormat> { it.mimeType.contains("mp4", true) }
                        .thenByDescending { it.bitrate }
                )
                .firstOrNull()
                ?: streams.filter { it.isProgressive }.minByOrNull { it.height }
        }
        val progressive = streams.filter { it.isProgressive }
        if (progressive.isNotEmpty()) {
            return progressive.firstOrNull { it.height == preferredHeight }
                ?: progressive.filter { it.height <= preferredHeight }.maxByOrNull { it.height }
                ?: progressive.maxByOrNull { it.height }
        }
        return streams.filter { it.hasVideo && it.hasAudio }.maxByOrNull { it.height }
    }

    fun playNext(entity: DownloadEntity) {
        val unified = PlaybackMediaItem.fromDownload(entity)
        val ctrl = mediaController
        val s = _state.value
        if (ctrl == null || s.mediaQueue.isEmpty()) {
            playQueue(listOf(entity), 0)
            return
        }
        val insertIdx = (s.currentIndex + 1).coerceIn(0, s.mediaQueue.size)
        val nextQueue = s.mediaQueue.toMutableList().apply { add(insertIdx, unified) }
        if (s.currentMedia?.isOnline == false) {
            toLocalMediaItem(entity)?.let { ctrl.addMediaItem(insertIdx.coerceAtMost(ctrl.mediaItemCount), it) }
        }
        _state.update { it.copy(mediaQueue = nextQueue) }
        persistQueueSnapshot()
    }

    fun addToQueue(entity: DownloadEntity) {
        val unified = PlaybackMediaItem.fromDownload(entity)
        val ctrl = mediaController
        val s = _state.value
        if (ctrl == null || s.mediaQueue.isEmpty()) {
            playQueue(listOf(entity), 0)
            return
        }
        if (s.currentMedia?.isOnline == false) {
            toLocalMediaItem(entity)?.let { ctrl.addMediaItem(it) }
        }
        _state.update { it.copy(mediaQueue = it.mediaQueue + unified) }
        persistQueueSnapshot()
    }

    fun addOnlineToQueue(item: YtMusicItem) {
        val unified = PlaybackMediaItem.fromYtMusic(item)
        if (_state.value.mediaQueue.isEmpty()) {
            playOnlineMusicQueue(listOf(item), 0)
        } else {
            _state.update { it.copy(mediaQueue = it.mediaQueue + unified) }
            persistQueueSnapshot()
        }
    }

    fun removeFromQueue(index: Int) {
        val s = _state.value
        if (index !in s.mediaQueue.indices) return
        val nextQueue = s.mediaQueue.toMutableList().apply { removeAt(index) }
        val ctrl = mediaController
        if (ctrl != null && s.currentMedia?.isOnline == false && index < ctrl.mediaItemCount) {
            ctrl.removeMediaItem(index)
        }
        val nextIdx = if (nextQueue.isEmpty()) -1 else s.currentIndex.coerceAtMost(nextQueue.lastIndex)
        _state.update {
            it.copy(
                mediaQueue = nextQueue,
                currentIndex = nextIdx,
                currentMedia = nextQueue.getOrNull(nextIdx),
            )
        }
        persistQueueSnapshot()
    }

    fun moveQueueItem(from: Int, to: Int) {
        val s = _state.value
        if (from !in s.mediaQueue.indices || to !in s.mediaQueue.indices || from == to) return
        val nextQueue = s.mediaQueue.toMutableList().apply {
            val moved = removeAt(from)
            add(to, moved)
        }
        val ctrl = mediaController
        if (ctrl != null && s.currentMedia?.isOnline == false && from < ctrl.mediaItemCount && to < ctrl.mediaItemCount) {
            ctrl.moveMediaItem(from, to)
        }
        val newCurrentIdx = nextQueue.indexOfFirst { it.id == s.currentMedia?.id }.takeIf { it >= 0 } ?: s.currentIndex
        _state.update { it.copy(mediaQueue = nextQueue, currentIndex = newCurrentIdx) }
        persistQueueSnapshot()
    }

    fun clearQueue() {
        mediaController?.clearMediaItems()
        _state.update {
            it.copy(
                mediaQueue = emptyList(),
                currentMedia = null,
                currentIndex = -1,
                isPlaying = false,
                positionMs = 0L,
                durationMs = 0L,
                activeVideoDetails = null,
                sponsorSegments = emptyList(),
            )
        }
        persistQueueSnapshot()
    }

    @OptIn(UnstableApi::class)
    fun attachExternalSubtitle(uri: Uri) {
        val current = _state.value.currentMedia?.localEntity ?: return
        val ctrl = mediaController ?: return
        val pos = ctrl.currentPosition
        val wasPlaying = ctrl.isPlaying
        val updatedItem = toLocalMediaItem(current, externalSubUri = uri) ?: return
        val idx = ctrl.currentMediaItemIndex
        ctrl.replaceMediaItem(idx, updatedItem)
        ctrl.seekTo(idx, pos)
        ctrl.prepare()
        if (wasPlaying) ctrl.play()
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
        if (ctrl.mediaItemCount == 0 && _state.value.currentMedia != null) {
            playMediaAtIndex(_state.value.currentIndex.coerceAtLeast(0))
            return
        }
        if (ctrl.isPlaying) ctrl.pause() else ctrl.play()
    }

    fun pause() {
        mediaController?.pause()
    }

    fun seekTo(positionMs: Long) {
        val ctrl = mediaController ?: return
        ctrl.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun seekBy(deltaMs: Long) {
        val ctrl = mediaController ?: return
        val next = (ctrl.currentPosition + deltaMs).coerceIn(0L, ctrl.duration.coerceAtLeast(0L))
        seekTo(next)
    }

    fun next() {
        val s = _state.value
        if (s.mediaQueue.size > 1) {
            val nextIdx = if (s.shuffleEnabled) {
                (s.mediaQueue.indices - s.currentIndex).randomOrNull() ?: 0
            } else {
                (s.currentIndex + 1) % s.mediaQueue.size
            }
            if (s.currentMedia?.isOnline == true || s.mediaQueue[nextIdx].isOnline) {
                playMediaAtIndex(nextIdx)
            } else {
                mediaController?.seekToNextMediaItem()
            }
        } else {
            mediaController?.seekToNextMediaItem()
        }
    }

    fun previous() {
        val s = _state.value
        if (s.positionMs > 4_000L) {
            seekTo(0L)
            return
        }
        if (s.mediaQueue.size > 1) {
            val prevIdx = if (s.currentIndex > 0) s.currentIndex - 1 else s.mediaQueue.lastIndex
            if (s.currentMedia?.isOnline == true || s.mediaQueue[prevIdx].isOnline) {
                playMediaAtIndex(prevIdx)
            } else {
                mediaController?.seekToPreviousMediaItem()
            }
        } else {
            mediaController?.seekToPreviousMediaItem()
        }
    }

    fun toggleShuffle() {
        val next = !_state.value.shuffleEnabled
        mediaController?.shuffleModeEnabled = next
        _state.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        mediaController?.repeatMode = next
        _state.update { it.copy(repeatMode = next) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        mediaController?.setPlaybackSpeed(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun updateSponsorBlockEnabled(enabled: Boolean) {
        _state.update { it.copy(sponsorBlockEnabled = enabled) }
    }

    fun updateAutoplayEnabled(enabled: Boolean) {
        _state.update { it.copy(autoplayEnabled = enabled) }
    }

    fun applyAudioEnhancements(state: AudioEnhancementState) {
        YoinkPlaybackService.audioEnhancements.apply(state)
        _state.update { it.copy(enhancements = state) }
    }

    private fun extractArtworkColor(url: String?) {
        val fallbackMesh = listOf(
            Color(0xFF3A1C71),
            Color(0xFF6B4EFF),
            Color(0xFF2B5876),
            Color(0xFF1F1638),
        )
        if (url.isNullOrBlank()) {
            _state.update {
                it.copy(
                    artworkAccentColor = Color(0xFFA78BFA),
                    meshColors = fallbackMesh,
                )
            }
            return
        }
        scope.launch(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .size(128)
                    .build()
                val result = imageLoader.execute(request) as? SuccessResult ?: return@runCatching
                val bmp: Bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching
                val palette = Palette.from(bmp).maximumColorCount(24).generate()
                val rawSwatches = listOfNotNull(
                    palette.vibrantSwatch,
                    palette.mutedSwatch,
                    palette.darkVibrantSwatch,
                    palette.lightVibrantSwatch,
                    palette.darkMutedSwatch,
                    palette.dominantSwatch,
                ).distinctBy { it.rgb }

                val accentSwatch = palette.lightVibrantSwatch
                    ?: palette.vibrantSwatch
                    ?: palette.dominantSwatch
                    ?: palette.mutedSwatch

                val liftedAccent = if (accentSwatch != null) {
                    val hsv = FloatArray(3)
                    android.graphics.Color.colorToHSV(accentSwatch.rgb, hsv)
                    hsv[2] = hsv[2].coerceAtLeast(0.84f)
                    hsv[1] = hsv[1].coerceAtMost(0.62f)
                    Color(android.graphics.Color.HSVToColor(hsv))
                } else {
                    Color(0xFFF5F5F7)
                }

                val meshList = rawSwatches.take(4).map { Color(it.rgb) }.toMutableList()
                while (meshList.size < 4) {
                    meshList.add(fallbackMesh[meshList.size])
                }

                _state.update {
                    it.copy(
                        artworkAccentColor = liftedAccent,
                        meshColors = meshList,
                    )
                }
            }
        }
    }

    private fun extractAudioSpec(entity: DownloadEntity) {
        val path = entity.filePath
        if (path.isNullOrBlank()) {
            _state.update { it.copy(audioSpecLine = entity.container.uppercase()) }
            return
        }
        scope.launch(Dispatchers.IO) {
            val parts = mutableListOf<String>()
            val ext = if (path.startsWith("content://")) {
                entity.container.uppercase()
            } else {
                path.substringAfterLast('.', entity.container).uppercase()
            }
            parts.add(ext)

            runCatching {
                val extractor = android.media.MediaExtractor()
                if (path.startsWith("content://")) {
                    extractor.setDataSource(context, Uri.parse(path), null)
                } else {
                    extractor.setDataSource(path)
                }
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(android.media.MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        if (fmt.containsKey(android.media.MediaFormat.KEY_SAMPLE_RATE)) {
                            val sr = fmt.getInteger(android.media.MediaFormat.KEY_SAMPLE_RATE)
                            parts.add(String.format("%.1f kHz", sr / 1000.0))
                        }
                        if (fmt.containsKey(android.media.MediaFormat.KEY_BIT_RATE)) {
                            val br = fmt.getInteger(android.media.MediaFormat.KEY_BIT_RATE)
                            if (br > 0) parts.add("${br / 1000} kbps")
                        }
                        if (fmt.containsKey(android.media.MediaFormat.KEY_CHANNEL_COUNT)) {
                            val ch = fmt.getInteger(android.media.MediaFormat.KEY_CHANNEL_COUNT)
                            parts.add(if (ch == 1) "Mono" else if (ch == 2) "Stereo" else "${ch}ch")
                        }
                        break
                    }
                }
                extractor.release()
            }

            if (parts.size == 1) {
                runCatching {
                    val retriever = android.media.MediaMetadataRetriever()
                    if (path.startsWith("content://")) {
                        retriever.setDataSource(context, Uri.parse(path))
                    } else {
                        retriever.setDataSource(path)
                    }
                    val br = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()
                    if (br != null && br > 0) parts.add("${br / 1000} kbps")
                    retriever.release()
                }
            }

            _state.update { it.copy(audioSpecLine = parts.joinToString(" · ")) }
        }
    }

    fun release() {
        persistCurrentPosition()
        persistQueueSnapshot()
        positionPollJob?.cancel()
        streamResolveJob?.cancel()
        autoplayJob?.cancel()
        mediaController?.removeListener(playerListener)
        mediaController?.release()
        mediaController = null
    }
}
