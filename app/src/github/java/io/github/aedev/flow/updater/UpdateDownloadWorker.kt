package io.github.aedev.flow.updater

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.android.EntryPointAccessors
import io.github.aedev.flow.MainActivity
import io.github.aedev.flow.R
import io.github.aedev.flow.data.update.UpdateEntryPoint
import io.github.aedev.flow.data.update.UpdateFailure
import io.github.aedev.flow.data.update.isHttpsUrl
import io.github.aedev.flow.data.update.isValidSha256
import io.github.aedev.flow.data.update.signedBySameKey
import io.github.aedev.flow.notification.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

private const val PROGRESS_NOTIFICATION_ID = 9998
private const val READY_NOTIFICATION_ID = 9999
private const val BUFFER_SIZE = 64 * 1024
private const val PROGRESS_STEP = 0.01f
private const val PROGRESS_INTERVAL_MS = 250L
private const val PERCENT = 100
private const val STORAGE_SAFETY_MARGIN_BYTES = 32L * 1024L * 1024L

/**
 * Downloads one Yoink release APK in the foreground over HTTPS with HTTP Range resume support,
 * pre-download storage checks, fail-closed SHA-256 verification across the full file, package
 * identity check, signing-certificate verification, and version-rollback prevention.
 */
class UpdateDownloadWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    private val version = inputData.getString(KEY_VERSION).orEmpty()

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(null)

    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val url = inputData.getString(KEY_URL)
            val expectedSha = inputData.getString(KEY_SHA256)
            val expectedSize = inputData.getLong(KEY_EXPECTED_SIZE, 0L)

            if (!isHttpsUrl(url)) return@withContext fail(UpdateFailure.NETWORK)
            // Fail closed: never install an APK without a valid 64-hex SHA-256 digest.
            if (!isValidSha256(expectedSha)) return@withContext fail(UpdateFailure.CHECKSUM)

            setForeground(foregroundInfo(null))
            val part = UpdateFiles.partFile(applicationContext, version)
            try {
                if (!hasEnoughStorage(part, expectedSize)) {
                    return@withContext fail(UpdateFailure.STORAGE)
                }
                downloadWithResume(url!!, part, expectedSize)
                setProgress(workDataOf(KEY_PHASE to PHASE_VERIFY))

                // Always hash the complete file from byte 0 (even after HTTP Range resume).
                val actualSha = computeFileSha256(part)
                if (!expectedSha!!.equals(actualSha, ignoreCase = true)) {
                    return@withContext fail(UpdateFailure.CHECKSUM, part)
                }

                val downloaded = archiveInfo(part) ?: return@withContext fail(UpdateFailure.PACKAGE, part)
                if (downloaded.packageName != applicationContext.packageName) {
                    return@withContext fail(UpdateFailure.PACKAGE, part)
                }

                val installed = installedInfo()
                if (installed != null) {
                    // Reject downgrades / rollbacks before handing the APK to PackageInstaller.
                    val downloadedCode = PackageInfoCompat.getLongVersionCode(downloaded)
                    val installedCode = PackageInfoCompat.getLongVersionCode(installed)
                    if (downloadedCode < installedCode) {
                        return@withContext fail(UpdateFailure.INCOMPATIBLE, part)
                    }
                    if (!signedBySameKey(signerDigests(downloaded), signerDigests(installed))) {
                        return@withContext fail(UpdateFailure.SIGNATURE, part)
                    }
                }

                val finalApk = UpdateFiles.apkFile(applicationContext, version)
                if (finalApk.exists()) finalApk.delete()
                if (!part.renameTo(finalApk)) return@withContext fail(UpdateFailure.STORAGE, part)

                notifyReady()
                Result.success()
            } catch (e: IOException) {
                // Keep partial file on transient network errors so the user can resume.
                val outOfSpace = e.message?.contains("ENOSPC", ignoreCase = true) == true
                fail(if (outOfSpace) UpdateFailure.STORAGE else UpdateFailure.NETWORK, if (outOfSpace) part else null)
            }
        }

    private fun hasEnoughStorage(
        part: File,
        expectedSize: Long,
    ): Boolean {
        val dir = part.parentFile ?: applicationContext.cacheDir
        val available = runCatching { StatFs(dir.path).availableBytes }.getOrDefault(Long.MAX_VALUE)
        val remaining = (expectedSize - part.length()).coerceAtLeast(0L)
        return if (expectedSize > 0L) {
            available >= remaining + STORAGE_SAFETY_MARGIN_BYTES
        } else {
            available >= STORAGE_SAFETY_MARGIN_BYTES
        }
    }

    private suspend fun downloadWithResume(
        url: String,
        target: File,
        knownTotal: Long,
    ) {
        val client =
            EntryPointAccessors
                .fromApplication(applicationContext, UpdateEntryPoint::class.java)
                .okHttpClient()
                .newBuilder()
                .cache(null)
                .build()

        val existingBytes = if (target.exists()) target.length().coerceAtLeast(0L) else 0L
        val reqBuilder = Request.Builder().url(url).get()
        if (existingBytes > 0L && (knownTotal <= 0L || existingBytes < knownTotal)) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            // Already completely downloaded.
            if (response.code == 416 && knownTotal > 0L && existingBytes == knownTotal) return
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            if (!isHttpsUrl(response.request.url.toString())) {
                throw IOException("Refused redirect to non-HTTPS URL")
            }

            val resuming = response.code == 206 && existingBytes > 0L
            val contentLength = response.body.contentLength().takeIf { it > 0L }
            val total =
                when {
                    resuming && contentLength != null -> existingBytes + contentLength
                    contentLength != null -> contentLength
                    knownTotal > 0L -> knownTotal
                    else -> null
                }
            var read = if (resuming) existingBytes else 0L
            var reported = -1f
            var reportedAt = 0L

            response.body.byteStream().use { input ->
                FileOutputStream(target, resuming).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        read += count
                        val progress = total?.let { (read.toFloat() / it.toFloat()).coerceIn(0f, 1f) }
                        val now = System.currentTimeMillis()
                        if (progress != null && progress - reported >= PROGRESS_STEP && now - reportedAt >= PROGRESS_INTERVAL_MS) {
                            reported = progress
                            reportedAt = now
                            setProgress(
                                workDataOf(
                                    KEY_PHASE to PHASE_DOWNLOAD,
                                    KEY_PROGRESS to progress,
                                    KEY_DOWNLOADED_BYTES to read,
                                    KEY_TOTAL_BYTES to (total ?: 0L),
                                ),
                            )
                            setForeground(foregroundInfo(progress))
                        }
                    }
                }
            }
        }
    }

    private fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun archiveInfo(apk: File): PackageInfo? =
        applicationContext.packageManager.getPackageArchiveInfo(apk.path, SIGNER_FLAGS)

    private fun installedInfo(): PackageInfo? =
        runCatching { applicationContext.packageManager.getPackageInfo(applicationContext.packageName, SIGNER_FLAGS) }.getOrNull()

    @Suppress("DEPRECATION")
    private fun signerDigests(info: PackageInfo?): Set<String> {
        val certificates =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info?.signingInfo?.let { signing ->
                    signing.apkContentsSigners.orEmpty().toList() + signing.signingCertificateHistory.orEmpty().toList()
                }
            } else {
                info?.signatures?.toList()
            }
        return certificates.orEmpty().mapTo(mutableSetOf()) { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }

    private fun fail(
        reason: UpdateFailure,
        part: File? = null,
    ): Result {
        part?.delete()
        return Result.failure(workDataOf(KEY_FAILURE to reason.name))
    }

    private fun foregroundInfo(progress: Float?): ForegroundInfo {
        val notification =
            NotificationCompat
                .Builder(applicationContext, NotificationHelper.CHANNEL_UPDATES)
                .setSmallIcon(R.drawable.ic_notification_logo)
                .setContentTitle(applicationContext.getString(R.string.update_downloading_notification, version))
                .setProgress(PERCENT, ((progress ?: 0f) * PERCENT).toInt(), progress == null)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(
                    0,
                    applicationContext.getString(R.string.cancel),
                    WorkManager.getInstance(applicationContext).createCancelPendingIntent(id),
                ).build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(PROGRESS_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    private fun notifyReady() {
        val open =
            Intent(applicationContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(NotificationHelper.EXTRA_OPEN_UPDATE, true)
        val notification =
            NotificationCompat
                .Builder(applicationContext, NotificationHelper.CHANNEL_UPDATES)
                .setSmallIcon(R.drawable.ic_notification_logo)
                .setContentTitle(applicationContext.getString(R.string.update_ready_notification, version))
                .setContentText(applicationContext.getString(R.string.update_ready_notification_text))
                .setContentIntent(
                    PendingIntent.getActivity(
                        applicationContext,
                        0,
                        open,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                ).setAutoCancel(true)
                .build()
        runCatching { NotificationManagerCompat.from(applicationContext).notify(READY_NOTIFICATION_ID, notification) }
    }

    companion object {
        const val KEY_URL = "url"
        const val KEY_SHA256 = "sha256"
        const val KEY_VERSION = "version"
        const val KEY_EXPECTED_SIZE = "expected_size"
        const val KEY_PHASE = "phase"
        const val KEY_PROGRESS = "progress"
        const val KEY_DOWNLOADED_BYTES = "downloaded_bytes"
        const val KEY_TOTAL_BYTES = "total_bytes"
        const val KEY_FAILURE = "failure"
        const val PHASE_DOWNLOAD = "download"
        const val PHASE_VERIFY = "verify"

        @Suppress("DEPRECATION")
        private val SIGNER_FLAGS =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    }
}

/** Where downloaded Yoink updates live: one directory in the cache, one file per version. */
internal object UpdateFiles {
    private const val DIRECTORY = "updates"

    private fun directory(context: Context) = File(context.cacheDir, DIRECTORY).apply { mkdirs() }

    fun apkFile(
        context: Context,
        version: String,
    ) = File(directory(context), "yoink-$version.apk")

    fun partFile(
        context: Context,
        version: String,
    ) = File(directory(context), "yoink-$version.apk.part")

    /** Deletes every downloaded update except [keepVersion]'s. */
    fun clean(
        context: Context,
        keepVersion: String?,
    ) {
        val keep = keepVersion?.let { apkFile(context, it).name }
        directory(context).listFiles()?.filter { it.name != keep }?.forEach { it.delete() }
    }
}
