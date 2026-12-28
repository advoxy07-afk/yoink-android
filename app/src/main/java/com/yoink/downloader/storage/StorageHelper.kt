package com.yoink.downloader.storage

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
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

    fun getTaskWorkDir(context: Context, taskId: String): File {
        val safeId = taskId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val dir = File(getTempWorkDir(context), safeId)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun cleanTaskWorkDir(context: Context, taskId: String) {
        runCatching {
            val safeId = taskId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            File(getTempWorkDir(context), safeId).deleteRecursively()
        }
    }

    fun cleanTempPartFiles(context: Context): Int {
        var removed = 0
        val dir = File(context.cacheDir, "yoink-work")
        if (!dir.exists()) return 0
        dir.walkBottomUp().forEach { file ->
            if (file != dir && file.delete()) removed++
        }
        return removed
    }

    /**
     * Exports a finished file from app-private storage into public Downloads/YOINK.
     * On Android 10+ (API 29+), uses MediaStore.Downloads so Scoped Storage never throws
     * EIO / EACCES / Permission denied and duplicate names are auto-suffixed safely.
     * Returns (uriOrPathString, byteSize).
     */
    fun exportToPublicDownloads(
        context: Context,
        sourceFile: File,
        customDir: String = "",
    ): Result<Pair<String, Long>> = runCatching {
        val fileSize = sourceFile.length()
        val displayName = sanitizeDisplayFilename(sourceFile.name)
        val mimeType = guessMimeType(displayName)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && customDir.isBlank()) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/YOINK")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore refused to create Downloads/YOINK/$displayName")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out, bufferSize = 64 * 1024) }
                } ?: throw IllegalStateException("Failed to open output stream for $displayName")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                return@runCatching uri.toString() to fileSize
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        }

        // Fallback for Android 8-9 or explicit custom directory
        val targetDir = getDefaultDownloadDir(customDir)
        var target = File(targetDir, displayName)
        if (target.exists()) {
            val stem = displayName.substringBeforeLast('.')
            val ext = displayName.substringAfterLast('.', "")
            var idx = 1
            while (target.exists() && idx < 500) {
                target = File(targetDir, if (ext.isNotEmpty()) "$stem ($idx).$ext" else "$stem ($idx)")
                idx++
            }
        }
        sourceFile.inputStream().use { input ->
            target.outputStream().use { out -> input.copyTo(out, bufferSize = 64 * 1024) }
        }
        scanMediaFile(context, target.absolutePath)
        target.absolutePath to target.length()
    }

    private fun sanitizeDisplayFilename(name: String): String {
        val cleaned = name
            .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        return cleaned.ifBlank { "yoink_${System.currentTimeMillis()}.mp4" }
    }

    fun mediaExists(context: Context, pathOrUri: String?): Boolean {
        if (pathOrUri.isNullOrBlank()) return false
        return if (pathOrUri.startsWith("content://")) {
            runCatching {
                context.contentResolver.openAssetFileDescriptor(Uri.parse(pathOrUri), "r")?.use { true } ?: false
            }.getOrDefault(false)
        } else {
            File(pathOrUri).exists()
        }
    }

    fun scanMediaFile(context: Context, filePath: String) {
        if (filePath.startsWith("content://")) return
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

    fun guessMimeType(filePathOrName: String): String {
        val ext = filePathOrName.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: when (ext) {
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "opus" -> "audio/opus"
            "ogg" -> "audio/ogg"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            else -> "*/*"
        }
    }

    private fun resolveUriAndMime(context: Context, pathOrUri: String): Pair<Uri, String>? {
        return if (pathOrUri.startsWith("content://")) {
            val uri = Uri.parse(pathOrUri)
            val mime = context.contentResolver.getType(uri) ?: guessMimeType(pathOrUri)
            uri to mime
        } else {
            val file = File(pathOrUri)
            if (!file.exists()) return null
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
            uri to guessMimeType(pathOrUri)
        }
    }

    fun createOpenFileIntent(context: Context, pathOrUri: String): Intent? {
        val (uri, mime) = resolveUriAndMime(context, pathOrUri) ?: return null
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createShareFileIntent(context: Context, pathOrUri: String): Intent? {
        val (uri, mime) = resolveUriAndMime(context, pathOrUri) ?: return null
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
