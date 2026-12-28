package com.yoink.downloader.downloader

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.yoink.downloader.YoinkApp

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CANCEL) {
            val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
            (context.applicationContext as? YoinkApp)?.queueManager?.cancel(taskId)
        }
    }

    companion object {
        const val ACTION_CANCEL = "com.yoink.downloader.ACTION_CANCEL_DOWNLOAD"
        const val EXTRA_TASK_ID = "task_id"
    }
}
