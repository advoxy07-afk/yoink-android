package io.github.aedev.flow.data.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Instant

private val ReleaseJson = Json { ignoreUnknownKeys = true }
private const val SHA256_PREFIX = "sha256:"
private const val APK_SUFFIX = ".apk"
private val NightlyApk = Regex("""(?:yoink|flow)-nightly-(\d+)\.apk""", RegexOption.IGNORE_CASE)

@Serializable
internal data class GitHubRelease(
    @SerialName("tag_name") val tagName: String = "",
    val name: String? = null,
    val body: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
internal data class GitHubAsset(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = "",
    val size: Long = 0,
    val digest: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

internal fun parseGitHubRelease(json: String): GitHubRelease = ReleaseJson.decodeFromString(GitHubRelease.serializer(), json)

internal fun parseGitHubReleases(json: String): List<GitHubRelease> =
    ReleaseJson.decodeFromString(ListSerializer(GitHubRelease.serializer()), json)

/** [release] as an [AppRelease] when it is newer than [currentVersion] and allowed on [channel]. */
internal fun GitHubRelease.toAppReleaseIfNewer(
    currentVersion: String,
    supportedAbis: List<String>,
    channel: UpdateChannel = UpdateChannel.STABLE,
    checksums: Map<String, String> = emptyMap(),
): AppRelease? {
    if (draft || tagName.isBlank()) return null
    if (channel == UpdateChannel.STABLE && prerelease) return null
    if (!AppVersions.isNewer(tagName, currentVersion)) return null
    val selected = selectApk(assets, supportedAbis)
    val resolvedSha =
        selected?.let { asset ->
            asset.digest?.takeIf { it.startsWith(SHA256_PREFIX, ignoreCase = true) }
                ?.removePrefix(SHA256_PREFIX)
                ?.lowercase()
                ?: checksums[asset.name]
        }
    return AppRelease(
        version = AppVersions.normalize(tagName),
        tag = tagName,
        notes = body.orEmpty(),
        publishedAt = publishedAt?.let { runCatching { Instant.parse(it) }.getOrNull() },
        pageUrl = htmlUrl,
        apk = selected?.toReleaseApk(resolvedSha),
        title = name?.takeIf { it.isNotBlank() } ?: "Yoink ${AppVersions.normalize(tagName)}",
        channel = if (prerelease) UpdateChannel.BETA else UpdateChannel.STABLE,
        isPrerelease = prerelease,
    )
}

/**
 * The rolling nightly release as an [AppRelease] when its build is newer than [currentRun]. Nightly
 * builds are told apart by their CI run number, which the APK's name carries, so a local build
 * (run 0) never offers one.
 */
internal fun GitHubRelease.toNightlyReleaseIfNewer(currentRun: Int): AppRelease? {
    if (draft || currentRun <= 0) return null
    val (apk, run) =
        assets
            .firstNotNullOfOrNull { asset -> NightlyApk.matchEntire(asset.name)?.let { asset to it.groupValues[1].toInt() } }
            ?: return null
    if (run <= currentRun) return null
    return AppRelease(
        version = AppVersions.nightly(run),
        tag = tagName,
        notes = filterNightlyNotes(body.orEmpty(), installedRun = currentRun),
        publishedAt = (apk.updatedAt ?: publishedAt)?.let { runCatching { Instant.parse(it) }.getOrNull() },
        pageUrl = htmlUrl,
        apk = apk.toReleaseApk(),
        title = name?.takeIf { it.isNotBlank() } ?: "Yoink Nightly #$run",
        channel = UpdateChannel.DEV,
        isPrerelease = true,
    )
}

/**
 * Picks the github-flavour APK for this device.
 * Supports Yoink release naming (`app-github-<abi>-release.apk`, `yoink-<abi>.apk`,
 * `yoink-github-<abi>.apk`, universal equivalents) and legacy `flow-<abi>.apk` / `flow.apk`
 * naming for backward test compatibility. Strictly excludes `foss`, `debug`, and `nightly` APKs.
 */
internal fun selectApk(
    assets: List<GitHubAsset>,
    supportedAbis: List<String>,
): GitHubAsset? {
    val github =
        assets.filter { asset ->
            val low = asset.name.lowercase()
            low.endsWith(APK_SUFFIX) &&
                !low.contains("foss") &&
                !low.contains("debug") &&
                !NightlyApk.matches(asset.name)
        }
    if (github.isEmpty()) return null

    // Exact ABI split match in device preference order.
    val abiMatch =
        supportedAbis.firstNotNullOfOrNull { abi ->
            val abiLow = abi.lowercase()
            github.firstOrNull { asset ->
                val low = asset.name.lowercase()
                low == "app-github-$abiLow-release.apk" ||
                    low == "yoink-github-$abiLow.apk" ||
                    low == "yoink-$abiLow.apk" ||
                    low == "flow-$abiLow.apk" ||
                    low.contains("-$abiLow")
            }
        }
    if (abiMatch != null) return abiMatch

    val universal =
        github.firstOrNull { asset ->
            val low = asset.name.lowercase()
            low == "app-github-universal-release.apk" ||
                low == "yoink-github-universal.apk" ||
                low == "yoink-universal.apk" ||
                low == "yoink.apk" ||
                low == "flow.apk" ||
                low.contains("universal")
        }
    if (universal != null) return universal

    // If the release clearly publishes ABI-specific splits without a universal fallback, return null
    // so an unsupported ABI never downloads the wrong architecture.
    val publishesSplits =
        github.any { asset ->
            val low = asset.name.lowercase()
            low.contains("arm64-v8a") || low.contains("armeabi-v7a") || low.contains("x86_64") || low.contains("flow-")
        }
    return if (publishesSplits) null else github.firstOrNull()
}

private fun GitHubAsset.toReleaseApk(overrideSha256: String? = null): ReleaseApk =
    ReleaseApk(
        name = name,
        url = downloadUrl,
        sizeBytes = size,
        sha256 =
            overrideSha256?.lowercase()
                ?: digest?.takeIf { it.startsWith(SHA256_PREFIX, ignoreCase = true) }
                    ?.removePrefix(SHA256_PREFIX)
                    ?.lowercase(),
    )
