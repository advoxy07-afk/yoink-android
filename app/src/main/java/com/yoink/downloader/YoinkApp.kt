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
import kotlinx.coroutines.launch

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
            val ver = engine.health.value.ytDlpVersion
            if (ver.isNotBlank() && ver != "Unavailable" && ver != "Checking...") {
                settingsStore.recordEngineVersion(ver)
            }
        }
    }
}
