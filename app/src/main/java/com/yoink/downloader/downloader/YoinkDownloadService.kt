package com.yoink.downloader.downloader

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder

class YoinkDownloadService : Service() {

    override fun onBind(intent: Intent?): IBinder {
        val activeCount = intent?.getIntExtra(EXTRA_ACTIVE_COUNT, 1) ?: 1
        startForeground(
            YoinkNotifications.SERVICE_NOTIFICATION_ID,
            YoinkNotifications.buildServiceNotification(this, activeCount),
        )
        return ServiceBinder()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        return super.onUnbind(intent)
    }

    inner class ServiceBinder : Binder() {
        fun getService(): YoinkDownloadService = this@YoinkDownloadService
    }

    companion object {
        const val EXTRA_ACTIVE_COUNT = "active_count"
    }
}
