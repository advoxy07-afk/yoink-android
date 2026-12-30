package io.github.aedev.flow.data.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant

private val ManifestJson = Json { ignoreUnknownKeys = true; isLenient = false }
private val Sha256Hex = Regex("^[0-9a-fA-F]{64}$")

/** Schema v1 update manifest published alongside Yoink GitHub Releases. */
@Serializable
data class UpdateManifest(
    val schemaVersion: Int = 1,
    val channel: String = UpdateChannel.STABLE.id,
    val tagName: String = "",
    val versionName: String = "",
    val versionCode: Long = 0L,
    val title: String = "",
    val publishedAt: String? = null,
    val minSdk: Int = 26,
    val prerelease: Boolean = false,
    val pageUrl: String = "",
    val releaseNotes: String = "",
    val assets: List<UpdateManifestAsset> = emptyList(),
)

@Serializable
data class UpdateManifestAsset(
    val name: String = "",
    val flavor: String = "github",
    val abi: String = "universal",
    val url: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
)

fun parseUpdateManifest(json: String): UpdateManifest = ManifestJson.decodeFromString(UpdateManifest.serializer(), json)

fun isValidSha256(value: String?): Boolean = value != null && Sha256Hex.matches(value.trim())

fun isHttpsUrl(url: String?): Boolean = url != null && url.trim().startsWith("https://", ignoreCase = true)

/**
 * Parses standard `SHA256SUMS.txt` lines (`<64-hex>  <filename>`) into a filename -> lowercase sha256 map.
 */
fun parseSha256Sums(text: String): Map<String, String> =
    buildMap {
        text.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val parts = trimmed.split(Regex("\\s+"), limit = 2)
            if (parts.size == 2 && isValidSha256(parts[0])) {
                val fileName = parts[1].removePrefix("*").trim()
                if (fileName.isNotEmpty()) put(fileName, parts[0].lowercase())
            }
        }
    }

/**
 * Converts a verified [UpdateManifest] into an [AppRelease] only when:
 * 1. Channel rules allow it (STABLE rejects prereleases).
 * 2. It is strictly newer than the installed build (by `versionCode` first, then semver).
 * 3. It selects a `github`-flavor, non-debug APK matching this device's ABI (or universal).
 */
fun UpdateManifest.toAppReleaseIfNewer(
    installedVersionName: String,
    installedVersionCode: Long,
    allowedChannel: UpdateChannel,
    supportedAbis: List<String>,
): AppRelease? {
    if (schemaVersion != 1 || versionName.isBlank()) return null
    if (allowedChannel == UpdateChannel.STABLE && prerelease) return null
    if (!AppVersions.isNewerRelease(
            candidateVersion = versionName,
            candidateCode = versionCode.takeIf { it > 0L },
            installedVersion = installedVersionName,
            installedCode = installedVersionCode.takeIf { it > 0L },
        )
    ) {
        return null
    }
    val chosen = selectManifestApk(assets, supportedAbis) ?: return null
    if (!isHttpsUrl(chosen.url) || !isValidSha256(chosen.sha256)) return null
    return AppRelease(
        version = AppVersions.normalize(versionName),
        tag = tagName.ifBlank { "v$versionName" },
        notes = releaseNotes,
        publishedAt = publishedAt?.let { runCatching { Instant.parse(it) }.getOrNull() },
        pageUrl = pageUrl.takeIf(::isHttpsUrl).orEmpty(),
        apk =
            ReleaseApk(
                name = chosen.name,
                url = chosen.url,
                sizeBytes = chosen.sizeBytes,
                sha256 = chosen.sha256.lowercase(),
            ),
        title = title.ifBlank { "Yoink $versionName" },
        versionCode = versionCode.takeIf { it > 0L },
        channel = UpdateChannel.fromId(channel),
        isPrerelease = prerelease,
        minSdk = minSdk.takeIf { it > 0 },
    )
}

internal fun selectManifestApk(
    assets: List<UpdateManifestAsset>,
    supportedAbis: List<String>,
): UpdateManifestAsset? {
    val eligible =
        assets.filter {
            it.flavor.equals("github", ignoreCase = true) &&
                it.name.endsWith(".apk", ignoreCase = true) &&
                !it.name.contains("debug", ignoreCase = true) &&
                !it.name.contains("foss", ignoreCase = true)
        }
    val exactAbi =
        supportedAbis.firstNotNullOfOrNull { abi ->
            eligible.firstOrNull { it.abi.equals(abi, ignoreCase = true) }
        }
    return exactAbi ?: eligible.firstOrNull { it.abi.equals("universal", ignoreCase = true) }
}
