package com.yoink.downloader.downloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.yoink.downloader.MainActivity
import com.yoink.downloader.R
import com.yoink.downloader.storage.StorageHelper

object YoinkNotifications {
    const val CHANNEL_ID = "yoink_downloads"
    const val SERVICE_NOTIFICATION_ID = 1001

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_downloads),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.channel_downloads_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun buildServiceNotification(context: Context, activeCount: Int): Notification {
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_yoink)
            .setContentTitle("YOINK is downloading")
            .setContentText(
                if (activeCount <= 1) "1 active transfer" else "$activeCount active transfers"
            )
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    fun notifyProgress(
        context: Context,
        taskId: String,
        title: String,
        progressPct: Int,
        detail: String,
    ) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val cancelIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_CANCEL
            putExtra(NotificationActionReceiver.EXTRA_TASK_ID, taskId)
        }
        val cancelPending = PendingIntent.getBroadcast(
            context,
            taskId.hashCode(),
            cancelIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_yoink)
            .setContentTitle(title)
            .setContentText(detail.ifBlank { "Downloading..." })
            .setProgress(100, progressPct.coerceIn(0, 100), progressPct <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Cancel", cancelPending)
            .build()
        nm.notify(taskId.hashCode(), notif)
    }

    fun notifyComplete(context: Context, taskId: String, title: String, filePath: String?) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val openPending = filePath?.let { StorageHelper.createOpenFileIntent(context, it) }?.let { intent ->
            PendingIntent.getActivity(
                context,
                taskId.hashCode(),
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_yoink)
            .setContentTitle("Yoinked!")
            .setContentText(title)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()
        nm.notify(taskId.hashCode(), notif)
    }

    fun notifyError(context: Context, taskId: String, title: String, error: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_yoink)
            .setContentTitle("Failed: $title")
            .setContentText(error)
            .setAutoCancel(true)
            .build()
        nm.notify(taskId.hashCode(), notif)
    }

    fun cancel(context: Context, taskId: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(taskId.hashCode())
    }
}
