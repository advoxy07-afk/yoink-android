package com.yoink.downloader

import android.app.Application
import com.yoink.downloader.data.db.YoinkDatabase
import com.yoink.downloader.data.settings.YoinkSettingsStore
import com.yoink.downloader.downloader.DownloadQueueManager
import com.yoink.downloader.downloader.YoinkEngine
import com.yoink.downloader.downloader.YoinkNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val AUTO_UPDATE_INTERVAL_MS = 24L * 60L * 60L * 1000L

class YoinkApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: YoinkDatabase
        private set
    lateinit var settingsStore: YoinkSettingsStore
        private set
    lateinit var engine: YoinkEngine
        private set
    lateinit var queueManager: DownloadQueueManager
        private set

    override fun onCreate() {
        super.onCreate()
        YoinkNotifications.createChannels(this)
        database = YoinkDatabase.getInstance(this)
        settingsStore = YoinkSettingsStore(this)
        engine = YoinkEngine(this)
        queueManager = DownloadQueueManager(
            context = this,
            engine = engine,
            downloadDao = database.downloadDao(),
            settingsStore = settingsStore,
        )

        appScope.launch {
            YoinkDatabase.seedDefaultsIfEmpty(database)
            engine.initialize()

            val currentVersion = engine.health.value.ytDlpVersion
            val settings = settingsStore.settingsFlow.first()
            if (currentVersion.isNotBlank() &&
                currentVersion != "Unavailable" &&
                currentVersion != "Checking..."
            ) {
                settingsStore.recordEngineVersion(currentVersion)
            }

            // Silently update yt-dlp after init (never racing YoutubeDL.init) once every 24h
            // or whenever the bundled version is from before the app was last updated.
            val stale = System.currentTimeMillis() - settings.lastEngineUpdateCheckMs > AUTO_UPDATE_INTERVAL_MS
            val needsFirstUpdate = settings.cachedYtDlpVersion.isBlank() || stale
            if (engine.health.value.ytDlpReady && needsFirstUpdate) {
                engine.updateYtDlp(settings.useNightlyChannel).onSuccess {
                    settingsStore.recordEngineVersion(engine.health.value.ytDlpVersion)
                }
            }
        }
    }
}
