package io.github.aedev.flow.data.update

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.aedev.flow.BuildConfig
import io.github.aedev.flow.data.local.LocalDataManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

const val YOINK_GITHUB_REPO = "advoxy07-afk/yoink-android"
private const val STABLE_RELEASE_API = "https://api.github.com/repos/$YOINK_GITHUB_REPO/releases/latest"
private const val ALL_RELEASES_API = "https://api.github.com/repos/$YOINK_GITHUB_REPO/releases?per_page=15"
private const val NIGHTLY_RELEASE_API = "https://api.github.com/repos/$YOINK_GITHUB_REPO/releases/tags/nightly"
private const val NIGHTLY_CHANNEL = "nightly"
private const val GITHUB_JSON = "application/vnd.github+json"
private const val PREFS_NAME = "yoink_updater_prefs"
private const val KEY_CHANNEL = "update_channel"
private const val KEY_CACHED_RELEASE_JSON = "cached_release_json_"
private const val KEY_CACHED_CHECKSUMS = "cached_checksums_"
private const val KEY_CACHED_MANIFEST = "cached_manifest_"
private const val KEY_AUTO_CHECK = "auto_check_enabled"
private const val KEY_LAST_CHECK_MS = "last_check_ms"

/**
 * Asks GitHub every time, but lets it answer "unchanged" via HTTP ETag (304 Not Modified),
 * minimizing bandwidth and API quota usage.
 */
private val ALWAYS_REVALIDATE = CacheControl.Builder().maxAge(0, TimeUnit.SECONDS).build()

internal fun releaseRequest(url: String): Request =
    Request
        .Builder()
        .url(url)
        .header("Accept", GITHUB_JSON)
        .cacheControl(ALWAYS_REVALIDATE)
        .build()

/** Rate-limit details parsed from GitHub REST API responses. */
data class RateLimitInfo(
    val isRateLimited: Boolean,
    val resetEpochSec: Long? = null,
)

internal fun inspectRateLimit(
    code: Int,
    remainingHeader: String?,
    resetHeader: String?,
): RateLimitInfo {
    val limited = code == 429 || (code == 403 && remainingHeader?.trim() == "0")
    val reset = resetHeader?.trim()?.toLongOrNull()
    return RateLimitInfo(isRateLimited = limited, resetEpochSec = reset)
}

/** Status of the most recent update check for display inside the Yoink Update Center. */
sealed interface UpdateCheckStatus {
    data object Idle : UpdateCheckStatus

    data object Checking : UpdateCheckStatus

    data object UpToDate : UpdateCheckStatus

    data class UpdateFound(val release: AppRelease) : UpdateCheckStatus

    data class RateLimited(val resetAt: Instant?) : UpdateCheckStatus

    data class Offline(val showingCached: Boolean) : UpdateCheckStatus

    data class Failed(val message: String) : UpdateCheckStatus
}

/** How the automatic checks space themselves out and which releases they may show. */
internal object UpdateSchedule {
    val COOLDOWN_MS: Long = TimeUnit.HOURS.toMillis(12)

    fun isDue(
        lastCheckMs: Long,
        nowMs: Long,
    ): Boolean = nowMs < lastCheckMs || nowMs - lastCheckMs >= COOLDOWN_MS

    fun mayAnnounce(
        version: String,
        skippedVersion: String?,
        announcedVersion: String?,
    ): Boolean = version != skippedVersion && version != announcedVersion

    /** The update page opens on every launch until the user skips the version or its download starts. */
    fun shouldOpenOnLaunch(
        version: String,
        skippedVersion: String?,
        download: UpdateDownload,
    ): Boolean = version != skippedVersion && (download is UpdateDownload.Idle || download is UpdateDownload.Failed)

    /** With the page turned off at launch, the launch check asks nothing and opens nothing. */
    suspend fun opensOnLaunch(
        pageOnLaunch: Boolean,
        check: suspend () -> Boolean,
    ): Boolean = pageOnLaunch && check()

    /** A launch reuses what this process already learned from GitHub and fetches only when it has asked nothing yet. */
    suspend fun <T> releaseForLaunch(
        alreadyFetched: Boolean,
        known: T?,
        fetch: suspend () -> T?,
    ): T? = if (alreadyFetched) known else fetch()
}

/**
 * The single authority for checking GitHub Releases for Yoink (`advoxy07-afk/yoink-android`).
 * Supports Stable (default), opt-in Beta, and opt-in Dev channels, manifest-first verification
 * (`update-manifest.json` / `SHA256SUMS.txt`), ETag revalidation, rate-limit handling, and
 * offline cache fallback. Zero Play Store dependencies.
 */
@Singleton
class UpdateRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val client: OkHttpClient,
        private val dataManager: LocalDataManager,
    ) {
        private val mutex = Mutex()
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        private val isNightlyBuild = BuildConfig.UPDATE_CHANNEL == NIGHTLY_CHANNEL

        private val _channel =
            MutableStateFlow(
                if (isNightlyBuild) {
                    UpdateChannel.DEV
                } else {
                    UpdateChannel.fromId(prefs.getString(KEY_CHANNEL, UpdateChannel.STABLE.id))
                },
            )
        val channel: StateFlow<UpdateChannel> = _channel.asStateFlow()

        private val _autoCheckEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_CHECK, true))
        val autoCheckEnabled: StateFlow<Boolean> = _autoCheckEnabled.asStateFlow()

        private val _lastCheckMs = MutableStateFlow(prefs.getLong(KEY_LAST_CHECK_MS, 0L))
        val lastCheckMs: StateFlow<Long> = _lastCheckMs.asStateFlow()

        private val _latest = MutableStateFlow<AppRelease?>(null)
        val latest: StateFlow<AppRelease?> = _latest.asStateFlow()

        private val _checkStatus = MutableStateFlow<UpdateCheckStatus>(UpdateCheckStatus.Idle)
        val checkStatus: StateFlow<UpdateCheckStatus> = _checkStatus.asStateFlow()

        private var fetchedThisProcess = false

        fun setChannel(newChannel: UpdateChannel) {
            if (isNightlyBuild || _channel.value == newChannel) return
            prefs.edit().putString(KEY_CHANNEL, newChannel.id).apply()
            _channel.value = newChannel
            fetchedThisProcess = false
            _latest.value = null
            _checkStatus.value = UpdateCheckStatus.Idle
        }

        fun setAutoCheckEnabled(enabled: Boolean) {
            prefs.edit().putBoolean(KEY_AUTO_CHECK, enabled).apply()
            _autoCheckEnabled.value = enabled
        }

        /** Checks GitHub now. Throws on failure so user-initiated checks can report accurate errors. */
        suspend fun fetch(): AppRelease? = mutex.withLock { fetchLocked(_channel.value) }

        /** For the launch page: reuses this process's known release, or performs one fetch. */
        suspend fun releaseForLaunch(): AppRelease? =
            mutex.withLock {
                UpdateSchedule.releaseForLaunch(fetchedThisProcess, _latest.value) {
                    runCatching { fetchLocked(_channel.value) }.getOrNull()
                }
            }

        /**
         * For the background notification worker: respects 12h cooldown, auto-check preference,
         * and never re-notifies a skipped or already-announced version.
         */
        suspend fun releaseToNotify(nowMs: Long = System.currentTimeMillis()): AppRelease? =
            mutex.withLock {
                if (!_autoCheckEnabled.value) return@withLock null
                if (!UpdateSchedule.isDue(dataManager.lastUpdateCheck.first(), nowMs)) return@withLock null
                val release = runCatching { fetchLocked(_channel.value) }.getOrNull() ?: return@withLock null
                if (!UpdateSchedule.mayAnnounce(
                        release.version,
                        dataManager.skippedUpdateVersion.first(),
                        dataManager.notifiedUpdateVersion.first(),
                    )
                ) {
                    return@withLock null
                }
                dataManager.setNotifiedUpdateVersion(release.version)
                release
            }

        suspend fun skip(version: String) = dataManager.setSkippedUpdateVersion(version)

        suspend fun skippedVersion(): String? = dataManager.skippedUpdateVersion.first()

        private suspend fun fetchLocked(targetChannel: UpdateChannel): AppRelease? {
            _checkStatus.value = UpdateCheckStatus.Checking
            return try {
                val release =
                    if (isNightlyBuild) {
                        fetchNightly()
                    } else {
                        fetchForChannel(targetChannel)
                    }
                val now = System.currentTimeMillis()
                dataManager.setLastUpdateCheck(now)
                prefs.edit().putLong(KEY_LAST_CHECK_MS, now).apply()
                _lastCheckMs.value = now
                _latest.value = release
                fetchedThisProcess = true
                _checkStatus.value = if (release != null) UpdateCheckStatus.UpdateFound(release) else UpdateCheckStatus.UpToDate
                release
            } catch (e: RateLimitException) {
                val reset = e.resetEpochSec?.let { Instant.ofEpochSecond(it) }
                _checkStatus.value = UpdateCheckStatus.RateLimited(reset)
                throw e
            } catch (e: IOException) {
                val cached = loadCachedRelease(targetChannel)
                if (cached != null) _latest.value = cached
                _checkStatus.value = UpdateCheckStatus.Offline(showingCached = cached != null)
                throw e
            } catch (e: Exception) {
                _checkStatus.value = UpdateCheckStatus.Failed(e.message ?: "Update check failed")
                throw e
            }
        }

        private suspend fun fetchNightly(): AppRelease? {
            val body = executeGet(NIGHTLY_RELEASE_API, releaseRequest(NIGHTLY_RELEASE_API))
            return parseGitHubRelease(body).toNightlyReleaseIfNewer(BuildConfig.NIGHTLY_RUN)
        }

        private suspend fun fetchForChannel(targetChannel: UpdateChannel): AppRelease? {
            val parsed: GitHubRelease =
                when (targetChannel) {
                    UpdateChannel.STABLE -> {
                        val body = executeGet(STABLE_RELEASE_API, releaseRequest(STABLE_RELEASE_API))
                        val r = parseGitHubRelease(body)
                        cacheText(KEY_CACHED_RELEASE_JSON + targetChannel.id, body)
                        r
                    }

                    UpdateChannel.BETA -> {
                        val body = executeGet(ALL_RELEASES_API, releaseRequest(ALL_RELEASES_API))
                        val list = parseGitHubReleases(body)
                        val candidate =
                            list.firstOrNull { !it.draft && it.prerelease }
                                ?: list.firstOrNull { !it.draft }
                                ?: return null
                        cacheText(KEY_CACHED_RELEASE_JSON + targetChannel.id, body)
                        candidate
                    }

                    UpdateChannel.DEV -> {
                        val body = executeGet(ALL_RELEASES_API, releaseRequest(ALL_RELEASES_API))
                        val list = parseGitHubReleases(body)
                        val candidate =
                            list.firstOrNull {
                                !it.draft && (
                                    it.tagName.contains("dev", ignoreCase = true) ||
                                        it.tagName.contains("nightly", ignoreCase = true) ||
                                        it.tagName.contains("debug", ignoreCase = true) ||
                                        it.prerelease
                                )
                            } ?: return null
                        cacheText(KEY_CACHED_RELEASE_JSON + targetChannel.id, body)
                        candidate
                    }
                }
            return resolveReleaseWithMetadata(parsed, targetChannel)
        }

        private suspend fun resolveReleaseWithMetadata(
            gh: GitHubRelease,
            targetChannel: UpdateChannel,
        ): AppRelease? {
            val abis = Build.SUPPORTED_ABIS.toList()
            val installedCode = BuildConfig.VERSION_CODE.toLong()
            val installedVersion = BuildConfig.VERSION_NAME

            // 1. Prefer signed/generated update-manifest.json attached to the release for authoritative versionCode + SHA-256.
            val manifestAsset =
                gh.assets.firstOrNull {
                    it.name.equals(targetChannel.manifestFileName, ignoreCase = true) ||
                        it.name.equals("update-manifest.json", ignoreCase = true)
                }
            if (manifestAsset != null && isHttpsUrl(manifestAsset.downloadUrl)) {
                val manifestText = runCatching { executePlainGet(manifestAsset.downloadUrl) }.getOrNull()
                if (!manifestText.isNullOrBlank()) {
                    cacheText(KEY_CACHED_MANIFEST + targetChannel.id, manifestText)
                    val manifest = runCatching { parseUpdateManifest(manifestText) }.getOrNull()
                    if (manifest != null) {
                        val fromManifest = manifest.toAppReleaseIfNewer(installedVersion, installedCode, targetChannel, abis)
                        if (fromManifest != null) return fromManifest
                        // Manifest is authoritative when valid and says this build is current or older.
                        return null
                    }
                }
            }

            // 2. Fallback to GitHub Releases API + optional SHA256SUMS.txt asset.
            val sumsAsset = gh.assets.firstOrNull { it.name.equals("SHA256SUMS.txt", ignoreCase = true) }
            val checksums =
                if (sumsAsset != null && isHttpsUrl(sumsAsset.downloadUrl)) {
                    val sumsText = runCatching { executePlainGet(sumsAsset.downloadUrl) }.getOrNull().orEmpty()
                    if (sumsText.isNotBlank()) cacheText(KEY_CACHED_CHECKSUMS + targetChannel.id, sumsText)
                    parseSha256Sums(sumsText)
                } else {
                    emptyMap()
                }
            return gh.toAppReleaseIfNewer(installedVersion, abis, targetChannel, checksums)
        }

        private fun loadCachedRelease(targetChannel: UpdateChannel): AppRelease? {
            val abis = Build.SUPPORTED_ABIS.toList()
            val installedCode = BuildConfig.VERSION_CODE.toLong()
            val cachedManifest = prefs.getString(KEY_CACHED_MANIFEST + targetChannel.id, null)
            if (!cachedManifest.isNullOrBlank()) {
                runCatching {
                    parseUpdateManifest(cachedManifest)
                        .toAppReleaseIfNewer(BuildConfig.VERSION_NAME, installedCode, targetChannel, abis)
                }.getOrNull()?.let { return it }
            }
            val cachedJson = prefs.getString(KEY_CACHED_RELEASE_JSON + targetChannel.id, null) ?: return null
            val checksums = parseSha256Sums(prefs.getString(KEY_CACHED_CHECKSUMS + targetChannel.id, null).orEmpty())
            return runCatching {
                val gh =
                    if (targetChannel == UpdateChannel.STABLE) {
                        parseGitHubRelease(cachedJson)
                    } else {
                        parseGitHubReleases(cachedJson).firstOrNull { !it.draft } ?: return null
                    }
                gh.toAppReleaseIfNewer(BuildConfig.VERSION_NAME, abis, targetChannel, checksums)
            }.getOrNull()
        }

        private suspend fun executeGet(
            url: String,
            request: Request,
        ): String =
            withContext(Dispatchers.IO) {
                require(isHttpsUrl(url)) { "Update endpoint must use HTTPS." }
                client.newCall(request).execute().use { response ->
                    handleResponseErrors(response)
                    response.body.string()
                }
            }

        private suspend fun executePlainGet(url: String): String =
            withContext(Dispatchers.IO) {
                require(isHttpsUrl(url)) { "Asset URL must use HTTPS." }
                val req = Request.Builder().url(url).get().cacheControl(ALWAYS_REVALIDATE).build()
                client.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Asset HTTP ${response.code}")
                    val body = response.body.string()
                    if (body.length > MAX_MANIFEST_BYTES) throw IOException("Manifest exceeded max allowed size.")
                    body
                }
            }

        private fun handleResponseErrors(response: Response) {
            if (response.isSuccessful) return
            val rl =
                inspectRateLimit(
                    code = response.code,
                    remainingHeader = response.header("X-RateLimit-Remaining"),
                    resetHeader = response.header("X-RateLimit-Reset"),
                )
            if (rl.isRateLimited) {
                throw RateLimitException(rl.resetEpochSec)
            }
            throw IOException("Update check failed: HTTP ${response.code}")
        }

        private fun cacheText(
            key: String,
            value: String,
        ) {
            prefs.edit().putString(key, value).apply()
        }

        private companion object {
            const val MAX_MANIFEST_BYTES = 1 * 1024 * 1024
        }
    }

class RateLimitException(
    val resetEpochSec: Long?,
) : IOException("GitHub API rate limit reached.")
