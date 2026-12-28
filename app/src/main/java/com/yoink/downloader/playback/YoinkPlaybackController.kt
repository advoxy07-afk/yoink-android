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
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val currentItem: DownloadEntity? = null,
    val queue: List<DownloadEntity> = emptyList(),
    val currentIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val artworkAccentColor: Color = Color(0xFF9E8CFF),
    val meshColors: List<Color> = listOf(
        Color(0xFF3A1C71),
        Color(0xFF6B4EFF),
        Color(0xFF2B5876),
        Color(0xFF1F1638),
    ),
    val audioSpecLine: String = "",
    val errorMessage: String? = null,
) {
    val hasMedia: Boolean get() = currentItem != null
    val isVideo: Boolean get() = currentItem?.mediaKind == "VIDEO"
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Single lifecycle-aware controller connected to YoinkPlaybackService via Media3 MediaController.
 * Never recreates ExoPlayer across screen navigations.
 */
class YoinkPlaybackController(
    private val context: Context,
    private val downloadDao: DownloadDao,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val imageLoader = ImageLoader(context)

    private var mediaController: MediaController? = null
    private var positionPollJob: Job? = null
    private var lastSavedPosMs = 0L
    private var queueMap = mutableMapOf<String, DownloadEntity>()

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
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) persistCurrentPosition()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val ctrl = mediaController ?: return
            _state.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = ctrl.duration.coerceAtLeast(0L),
                    positionMs = ctrl.currentPosition.coerceAtLeast(0L),
                )
            }
            if (playbackState == Player.STATE_ENDED) persistCurrentPosition()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId ?: return
            val entity = queueMap[id] ?: return
            val ctrl = mediaController
            _state.update {
                it.copy(
                    currentItem = entity,
                    currentIndex = ctrl?.currentMediaItemIndex ?: it.currentIndex,
                    durationMs = (ctrl?.duration ?: 0L).coerceAtLeast(0L),
                    positionMs = (ctrl?.currentPosition ?: 0L).coerceAtLeast(0L),
                    errorMessage = null,
                )
            }
            scope.launch(Dispatchers.IO) { downloadDao.incrementPlayCount(entity.id) }
            extractArtworkColor(entity.thumbnailUrl)
            extractAudioSpec(entity)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    errorMessage = error.localizedMessage ?: "Playback failed for this file.",
                )
            }
        }
    }

    private fun startPositionTicker() {
        positionPollJob?.cancel()
        positionPollJob = scope.launch {
            while (isActive) {
                val ctrl = mediaController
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
                    if (ctrl.isPlaying && kotlin.math.abs(pos - lastSavedPosMs) > 5_000L) {
                        persistCurrentPosition()
                    }
                }
                delay(300L)
            }
        }
    }

    private fun persistCurrentPosition() {
        val current = _state.value.currentItem ?: return
        val pos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: return
        lastSavedPosMs = pos
        scope.launch(Dispatchers.IO) {
            downloadDao.updatePlaybackPosition(current.id, pos)
        }
    }

    private fun toMediaItem(entity: DownloadEntity, externalSubUri: Uri? = null): MediaItem? {
        val path = entity.filePath ?: return null
        if (!com.yoink.downloader.storage.StorageHelper.mediaExists(context, path)) return null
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

    fun playQueue(
        items: List<DownloadEntity>,
        startIndex: Int = 0,
        resumeLastPosition: Boolean = true,
    ) {
        connect()
        val ctrl = mediaController
        val valid = items.filter { com.yoink.downloader.storage.StorageHelper.mediaExists(context, it.filePath) }
        if (valid.isEmpty()) {
            _state.update { it.copy(errorMessage = "File is missing on device storage.") }
            return
        }

        val safeIndex = startIndex.coerceIn(0, valid.lastIndex)
        val target = valid[safeIndex]
        queueMap = valid.associateBy { it.id }.toMutableMap()

        if (ctrl == null) {
            // Retry shortly after async MediaController finishes connecting
            scope.launch {
                delay(250L)
                playQueue(valid, safeIndex, resumeLastPosition)
            }
            return
        }

        val mediaItems = valid.mapNotNull { toMediaItem(it) }
        val startPos = if (resumeLastPosition && target.lastPositionMs > 3_000L &&
            (target.durationSeconds <= 0 || target.lastPositionMs < target.durationSeconds * 1000L - 5_000L)
        ) {
            target.lastPositionMs
        } else {
            0L
        }

        ctrl.setMediaItems(mediaItems, safeIndex, startPos)
        ctrl.prepare()
        ctrl.play()

        _state.update {
            it.copy(
                currentItem = target,
                queue = valid,
                currentIndex = safeIndex,
                positionMs = startPos,
                errorMessage = null,
            )
        }
        scope.launch(Dispatchers.IO) { downloadDao.incrementPlayCount(target.id) }
        extractArtworkColor(target.thumbnailUrl)
        extractAudioSpec(target)
    }

    fun playNext(entity: DownloadEntity) {
        val ctrl = mediaController ?: run {
            playQueue(listOf(entity), 0)
            return
        }
        val mediaItem = toMediaItem(entity) ?: return
        queueMap[entity.id] = entity
        val insertIdx = (ctrl.currentMediaItemIndex + 1).coerceAtMost(ctrl.mediaItemCount)
        ctrl.addMediaItem(insertIdx, mediaItem)
        val updatedQueue = _state.value.queue.toMutableList().apply {
            add(insertIdx.coerceIn(0, size), entity)
        }
        _state.update { it.copy(queue = updatedQueue) }
    }

    fun addToQueue(entity: DownloadEntity) {
        val ctrl = mediaController ?: run {
            playQueue(listOf(entity), 0)
            return
        }
        if (ctrl.mediaItemCount == 0) {
            playQueue(listOf(entity), 0)
            return
        }
        val mediaItem = toMediaItem(entity) ?: return
        queueMap[entity.id] = entity
        ctrl.addMediaItem(mediaItem)
        _state.update { it.copy(queue = it.queue + entity) }
    }

    fun removeFromQueue(index: Int) {
        val ctrl = mediaController ?: return
        if (index !in 0 until ctrl.mediaItemCount) return
        ctrl.removeMediaItem(index)
        val nextQueue = _state.value.queue.toMutableList().apply {
            if (index in indices) removeAt(index)
        }
        _state.update {
            it.copy(
                queue = nextQueue,
                currentIndex = ctrl.currentMediaItemIndex,
                currentItem = nextQueue.getOrNull(ctrl.currentMediaItemIndex),
            )
        }
    }

    fun moveQueueItem(from: Int, to: Int) {
        val ctrl = mediaController ?: return
        if (from !in 0 until ctrl.mediaItemCount || to !in 0 until ctrl.mediaItemCount || from == to) return
        ctrl.moveMediaItem(from, to)
        val nextQueue = _state.value.queue.toMutableList().apply {
            val moved = removeAt(from)
            add(to, moved)
        }
        _state.update { it.copy(queue = nextQueue, currentIndex = ctrl.currentMediaItemIndex) }
    }

    fun clearQueue() {
        mediaController?.clearMediaItems()
        _state.update {
            it.copy(
                queue = emptyList(),
                currentItem = null,
                currentIndex = -1,
                isPlaying = false,
                positionMs = 0L,
                durationMs = 0L,
            )
        }
    }

    @OptIn(UnstableApi::class)
    fun attachExternalSubtitle(uri: Uri) {
        val current = _state.value.currentItem ?: return
        val ctrl = mediaController ?: return
        val pos = ctrl.currentPosition
        val wasPlaying = ctrl.isPlaying
        val updatedItem = toMediaItem(current, externalSubUri = uri) ?: return
        val idx = ctrl.currentMediaItemIndex
        ctrl.replaceMediaItem(idx, updatedItem)
        ctrl.seekTo(idx, pos)
        ctrl.prepare()
        if (wasPlaying) ctrl.play()
    }

    fun togglePlayPause() {
        val ctrl = mediaController ?: return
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
        mediaController?.seekToNextMediaItem()
    }

    fun previous() {
        mediaController?.seekToPreviousMediaItem()
    }

    fun toggleShuffle() {
        val ctrl = mediaController ?: return
        ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val ctrl = mediaController ?: return
        ctrl.repeatMode = when (ctrl.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        mediaController?.setPlaybackSpeed(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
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
                    artworkAccentColor = Color(0xFF9E8CFF),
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
                val palette = Palette.from(bmp).maximumColorCount(16).generate()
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
        positionPollJob?.cancel()
        mediaController?.removeListener(playerListener)
        mediaController?.release()
        mediaController = null
    }
}
