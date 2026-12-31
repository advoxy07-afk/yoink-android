package io.github.aedev.flow.data.update

import java.time.Instant

/** A published Yoink release that is newer than the running build. */
data class AppRelease(
    val version: String,
    val tag: String,
    val notes: String,
    val publishedAt: Instant?,
    val pageUrl: String,
    val apk: ReleaseApk?,
    val title: String = "",
    val versionCode: Long? = null,
    val channel: UpdateChannel = UpdateChannel.STABLE,
    val isPrerelease: Boolean = false,
    val minSdk: Int? = null,
)

/** The APK this device should install: the build for its ABI, with the size and SHA-256 digest published for it. */
data class ReleaseApk(
    val name: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String?,
)

/** Orders dotted semantic version names and monotonic Android versionCodes. */
object AppVersions {
    fun normalize(version: String): String = version.trim().removePrefix("v").substringBefore('-')

    fun nightly(run: Int): String = "nightly.$run"

    /** The running build as the update page names it. */
    fun installedLabel(
        versionName: String,
        nightlyRun: Int,
    ): String = if (nightlyRun > 0) nightly(nightlyRun) else normalize(versionName)

    fun isNewer(
        candidate: String,
        current: String,
    ): Boolean {
        val candidateParts = normalize(candidate).split('.').map { it.toIntOrNull() ?: 0 }
        val currentParts = normalize(current).split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(candidateParts.size, currentParts.size)) {
            val a = candidateParts.getOrElse(i) { 0 }
            val b = currentParts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /**
     * Authoritative update comparison: uses Android `versionCode` whenever both sides report one
     * (prevents downgrades and distinguishes beta/patch rebuilds sharing a base semver), and falls
     * back cleanly to numeric semver comparison when `versionCode` is unavailable.
     */
    fun isNewerRelease(
        candidateVersion: String,
        candidateCode: Long?,
        installedVersion: String,
        installedCode: Long?,
    ): Boolean {
        if (candidateCode != null && installedCode != null && candidateCode > 0L && installedCode > 0L) {
            return candidateCode > installedCode
        }
        return isNewer(candidateVersion, installedVersion)
    }
}
