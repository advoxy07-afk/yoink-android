package com.yoink.downloader.downloader

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import com.yausername.youtubedl_android.YoutubeDL
import com.yoink.downloader.core.DownloadRequestSpec
import com.yoink.downloader.core.DownloadStatus
import com.yoink.downloader.data.db.DownloadDao
import com.yoink.downloader.data.db.DownloadEntity
import com.yoink.downloader.data.settings.YoinkSettings
import com.yoink.downloader.data.settings.YoinkSettingsStore
import com.yoink.downloader.storage.StorageHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DownloadQueueManager(
    private val context: Context,
    private val engine: YoinkEngine,
    private val downloadDao: DownloadDao,
    private val settingsStore: YoinkSettingsStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private var serviceBound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            serviceBound = true
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            serviceBound = false
        }
    }

    init {
        scope.launch {
            recoverInterruptedTasks()
            pumpQueue()
        }
    }

    private suspend fun recoverInterruptedTasks() {
        val unfinished = downloadDao.getUnfinished()
        unfinished.forEach { task ->
            if (task.parsedStatus == DownloadStatus.RUNNING || task.parsedStatus == DownloadStatus.FETCHING) {
                downloadDao.updateProgress(
                    id = task.id,
                    status = DownloadStatus.CANCELED.name,
                    progress = task.progress,
                    line = "Interrupted — tap retry to resume",
                    eta = null,
                    filePath = task.filePath,
                    fileSize = task.fileSizeBytes,
                    error = null,
                )
            }
        }
    }

    suspend fun findDuplicate(url: String, formatLabel: String): DownloadEntity? =
        downloadDao.findCompletedDuplicate(url, formatLabel)

    suspend fun enqueue(spec: DownloadRequestSpec, settings: YoinkSettings? = null): String {
        val cfg = settings ?: settingsStore.settingsFlow.first()
        val id = UUID.randomUUID().toString()
        val entity = DownloadEntity(
            id = id,
            url = spec.url,
            title = spec.title,
            creator = spec.creator,
            platform = spec.platform,
            thumbnailUrl = spec.thumbnailUrl,
            durationSeconds = spec.durationSeconds,
            mediaKind = spec.choice.kind.name,
            formatLabel = spec.choice.label,
            container = spec.choice.container,
            selector = spec.choice.selector,
            status = DownloadStatus.QUEUED.name,
            statusLine = "Queued",
            estimatedBytes = spec.choice.estimatedBytes,
            embedMetadata = spec.embedMetadata,
            embedThumbnail = spec.embedThumbnail,
            embedSubtitles = spec.embedSubtitles,
            subtitleLang = spec.subtitleLang,
            autoCaptions = spec.autoCaptions,
            useAria2c = spec.useAria2c || cfg.useAria2c,
            filenameTemplate = spec.filenameTemplate.ifBlank { cfg.filenameTemplate },
            customArgs = spec.customArgs,
        )
        downloadDao.upsert(entity)
        pumpQueue()
        return id
    }

    fun cancel(taskId: String) {
        scope.launch {
            engine.cancel(taskId)
            activeJobs.remove(taskId)?.cancel()
            YoinkNotifications.cancel(context, taskId)
            val existing = downloadDao.getById(taskId) ?: return@launch
            downloadDao.updateProgress(
                id = taskId,
                status = DownloadStatus.CANCELED.name,
                progress = existing.progress,
                line = "Canceled",
                eta = null,
                filePath = existing.filePath,
                fileSize = existing.fileSizeBytes,
                error = null,
            )
            syncServiceState()
            pumpQueue()
        }
    }

    fun retry(taskId: String) {
        scope.launch {
            val existing = downloadDao.getById(taskId) ?: return@launch
            downloadDao.updateProgress(
                id = taskId,
                status = DownloadStatus.QUEUED.name,
                progress = 0f,
                line = "Queued for retry",
                eta = null,
                filePath = null,
                fileSize = null,
                error = null,
            )
            pumpQueue()
        }
    }

    fun delete(taskId: String) {
        scope.launch {
            if (activeJobs.containsKey(taskId)) {
                engine.cancel(taskId)
                activeJobs.remove(taskId)?.cancel()
            }
            YoinkNotifications.cancel(context, taskId)
            downloadDao.deleteById(taskId)
            syncServiceState()
        }
    }

    fun clearCompleted() {
        scope.launch { downloadDao.deleteByStatus(DownloadStatus.COMPLETED.name) }
    }

    fun clearFailed() {
        scope.launch {
            downloadDao.deleteByStatus(DownloadStatus.FAILED.name)
            downloadDao.deleteByStatus(DownloadStatus.CANCELED.name)
        }
    }

    fun pumpQueue() {
        scope.launch {
            val cfg = settingsStore.settingsFlow.first()
            val maxSlots = cfg.maxConcurrentDownloads.coerceIn(1, 3)
            if (activeJobs.size >= maxSlots) return@launch

            if (cfg.wifiOnly && !StorageHelper.isOnWifi(context)) {
                return@launch
            }

            val queued = downloadDao.getUnfinished()
                .filter { it.parsedStatus == DownloadStatus.QUEUED && !activeJobs.containsKey(it.id) }
                .sortedBy { it.createdAt }

            val available = (maxSlots - activeJobs.size).coerceAtLeast(0)
            queued.take(available).forEach { entity ->
                startTask(entity, cfg)
            }
        }
    }

    private fun startTask(entity: DownloadEntity, cfg: YoinkSettings) {
        val job = scope.launch {
            var lastDbEmit = 0L
            downloadDao.updateProgress(
                id = entity.id,
                status = DownloadStatus.RUNNING.name,
                progress = 0.01f,
                line = "Starting yt-dlp...",
                eta = null,
                filePath = null,
                fileSize = null,
                error = null,
            )
            syncServiceState()

            val outputDir = StorageHelper.getDefaultDownloadDir(cfg.customOutputDir)
            var attempt = 0
            val maxAttempts = 1 + cfg.autoRetryCount.coerceIn(0, 3)
            var finalResult: Result<Pair<String?, Long?>> = Result.failure(IllegalStateException("Not started"))

            while (attempt < maxAttempts) {
                attempt++
                finalResult = engine.download(entity, outputDir) { progress, eta, line ->
                    val now = System.currentTimeMillis()
                    if (now - lastDbEmit >= 450L || progress >= 0.99f) {
                        lastDbEmit = now
                        scope.launch {
                            downloadDao.updateProgress(
                                id = entity.id,
                                status = DownloadStatus.RUNNING.name,
                                progress = progress,
                                line = line.take(120),
                                eta = eta,
                                filePath = null,
                                fileSize = null,
                                error = null,
                            )
                            YoinkNotifications.notifyProgress(
                                context = context,
                                taskId = entity.id,
                                title = entity.title,
                                progressPct = (progress * 100).toInt(),
                                detail = line.take(80),
                            )
                        }
                    }
                }
                if (finalResult.isSuccess || finalResult.exceptionOrNull() is YoutubeDL.CanceledException) {
                    break
                }
            }

            activeJobs.remove(entity.id)

            finalResult
                .onSuccess { (path, size) ->
                    downloadDao.updateProgress(
                        id = entity.id,
                        status = DownloadStatus.COMPLETED.name,
                        progress = 1f,
                        line = "Saved to Downloads/YOINK",
                        eta = 0L,
                        filePath = path,
                        fileSize = size,
                        error = null,
                    )
                    YoinkNotifications.notifyComplete(context, entity.id, entity.title, path)
                }
                .onFailure { err ->
                    if (err is YoutubeDL.CanceledException) return@onFailure
                    val message = (err.localizedMessage ?: "Download failed").take(260)
                    downloadDao.updateProgress(
                        id = entity.id,
                        status = DownloadStatus.FAILED.name,
                        progress = 0f,
                        line = "Failed",
                        eta = null,
                        filePath = null,
                        fileSize = null,
                        error = message,
                    )
                    YoinkNotifications.notifyError(context, entity.id, entity.title, message)
                }

            syncServiceState()
            pumpQueue()
        }
        activeJobs[entity.id] = job
    }

    private fun syncServiceState() {
        val count = activeJobs.size
        if (count > 0 && !serviceBound) {
            runCatching {
                val intent = Intent(context, YoinkDownloadService::class.java).apply {
                    putExtra(YoinkDownloadService.EXTRA_ACTIVE_COUNT, count)
                }
                context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            }
        } else if (count == 0 && serviceBound) {
            runCatching {
                serviceBound = false
                context.unbindService(connection)
            }
        }
    }
}
