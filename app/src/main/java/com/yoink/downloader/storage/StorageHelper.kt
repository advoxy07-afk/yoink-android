package com.yoink.downloader.storage

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.os.StatFs
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File

object StorageHelper {

    fun getDefaultDownloadDir(customDir: String = ""): File {
        if (customDir.isNotBlank()) {
            val custom = File(customDir)
            if (custom.exists() || custom.mkdirs()) return custom
        }
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val yoinkDir = File(downloads, "YOINK")
        if (!yoinkDir.exists()) {
            yoinkDir.mkdirs()
        }
        return yoinkDir
    }

    fun getAvailableBytes(customDir: String = ""): Long {
        return try {
            val dir = getDefaultDownloadDir(customDir)
            val target = if (dir.exists()) dir else Environment.getDataDirectory()
            val stat = StatFs(target.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            0L
        }
    }

    fun getTempWorkDir(context: Context): File {
        val dir = File(context.cacheDir, "yoink-work")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun cleanTempPartFiles(context: Context): Int {
        var removed = 0
        val dir = File(context.cacheDir, "yoink-work")
        if (!dir.exists()) return 0
        dir.listFiles()?.forEach { file ->
            if (file.isFile && (file.name.endsWith(".part") || file.name.endsWith(".ytdl"))) {
                if (file.delete()) removed++
            }
        }
        return removed
    }

    fun scanMediaFile(context: Context, filePath: String) {
        val file = File(filePath)
        if (!file.exists()) return
        val mime = guessMimeType(filePath)
        MediaScannerConnection.scanFile(
            context,
            arrayOf(file.absolutePath),
            arrayOf(mime),
            null,
        )
    }

    fun guessMimeType(filePath: String): String {
        val ext = filePath.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: when (ext) {
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "opus" -> "audio/opus"
            "wav" -> "audio/wav"
            else -> "*/*"
        }
    }

    fun createOpenFileIntent(context: Context, filePath: String): Intent? {
        val file = File(filePath)
        if (!file.exists()) return null
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, guessMimeType(filePath))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createShareFileIntent(context: Context, filePath: String): Intent? {
        val file = File(filePath)
        if (!file.exists()) return null
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val mime = guessMimeType(filePath)
        return Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData(null, arrayOf(mime), ClipData.Item(uri))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun isOnWifi(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
