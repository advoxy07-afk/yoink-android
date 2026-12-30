package io.github.aedev.flow.data.update

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.ui.screens.update.UpdateStage
import io.github.aedev.flow.ui.screens.update.updateStage
import org.junit.Test

class UpdateManifestAndChannelTest {
    private val validSha = "a".repeat(64)

    @Test
    fun `parses valid manifest and selects matching github release apk`() {
        val json =
            """
            {
              "schemaVersion": 1,
              "channel": "stable",
              "tagName": "v3.4.0",
              "versionName": "3.4.0",
              "versionCode": 34000,
              "title": "Yoink 3.4.0",
              "publishedAt": "2026-12-30T10:00:00Z",
              "minSdk": 26,
              "prerelease": false,
              "pageUrl": "https://github.com/advoxy07-afk/yoink-android/releases/tag/v3.4.0",
              "releaseNotes": "## New\n- Update Center",
              "assets": [
                {"name": "app-foss-arm64-v8a-release.apk", "flavor": "foss", "abi": "arm64-v8a", "url": "https://github.com/x/f.apk", "sizeBytes": 100, "sha256": "$validSha"},
                {"name": "app-github-arm64-v8a-debug.apk", "flavor": "github", "abi": "arm64-v8a", "url": "https://github.com/x/d.apk", "sizeBytes": 100, "sha256": "$validSha"},
                {"name": "app-github-arm64-v8a-release.apk", "flavor": "github", "abi": "arm64-v8a", "url": "https://github.com/x/r.apk", "sizeBytes": 200, "sha256": "$validSha"}
              ]
            }
            """.trimIndent()

        val release =
            parseUpdateManifest(json).toAppReleaseIfNewer(
                installedVersionName = "3.3.0-yoink",
                installedVersionCode = 330L,
                allowedChannel = UpdateChannel.STABLE,
                supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
            )

        assertThat(release).isNotNull()
        assertThat(release?.version).isEqualTo("3.4.0")
        assertThat(release?.versionCode).isEqualTo(34000L)
        assertThat(release?.apk?.name).isEqualTo("app-github-arm64-v8a-release.apk")
        assertThat(release?.apk?.sha256).isEqualTo(validSha)
    }

    @Test
    fun `rejects prerelease manifest on stable channel and accepts on beta channel`() {
        val manifest =
            UpdateManifest(
                schemaVersion = 1,
                channel = "beta",
                tagName = "v3.4.0-beta.1",
                versionName = "3.4.0-beta.1",
                versionCode = 34001L,
                prerelease = true,
                assets =
                    listOf(
                        UpdateManifestAsset(
                            name = "app-github-universal-release.apk",
                            flavor = "github",
                            abi = "universal",
                            url = "https://github.com/advoxy07-afk/yoink-android/releases/download/v3.4.0-beta.1/app-github-universal-release.apk",
                            sizeBytes = 1000L,
                            sha256 = validSha,
                        ),
                    ),
            )
        assertThat(manifest.toAppReleaseIfNewer("3.3.0", 330L, UpdateChannel.STABLE, listOf("arm64-v8a"))).isNull()
        assertThat(manifest.toAppReleaseIfNewer("3.3.0", 330L, UpdateChannel.BETA, listOf("arm64-v8a"))).isNotNull()
    }

    @Test
    fun `versionCode prevents rollback even if version string looks newer`() {
        assertThat(
            AppVersions.isNewerRelease(
                candidateVersion = "9.9.9",
                candidateCode = 320L,
                installedVersion = "3.3.0",
                installedCode = 330L,
            ),
        ).isFalse()
        assertThat(
            AppVersions.isNewerRelease(
                candidateVersion = "3.3.0",
                candidateCode = 331L,
                installedVersion = "3.3.0",
                installedCode = 330L,
            ),
        ).isTrue()
    }

    @Test
    fun `rejects non-https url or missing sha256 in manifest`() {
        val httpAsset = UpdateManifestAsset("app-github-universal-release.apk", "github", "universal", "http://example.com/a.apk", 10L, validSha)
        val badSha = UpdateManifestAsset("app-github-universal-release.apk", "github", "universal", "https://example.com/a.apk", 10L, "not-a-hash")
        val base = UpdateManifest(schemaVersion = 1, versionName = "4.0.0", versionCode = 40000L)

        assertThat(base.copy(assets = listOf(httpAsset)).toAppReleaseIfNewer("3.3.0", 330L, UpdateChannel.STABLE, listOf("arm64-v8a"))).isNull()
        assertThat(base.copy(assets = listOf(badSha)).toAppReleaseIfNewer("3.3.0", 330L, UpdateChannel.STABLE, listOf("arm64-v8a"))).isNull()
    }

    @Test
    fun `parses SHA256SUMS lines and ignores comments`() {
        val text =
            """
            # checksums
            $validSha  app-github-arm64-v8a-release.apk
            invalid line here
            ${"B".repeat(64)} *app-github-universal-release.apk
            """.trimIndent()
        val map = parseSha256Sums(text)
        assertThat(map).containsEntry("app-github-arm64-v8a-release.apk", validSha)
        assertThat(map).containsEntry("app-github-universal-release.apk", "b".repeat(64))
    }

    @Test
    fun `selectApk supports Yoink release names and rejects debug and foss`() {
        val assets =
            listOf(
                GitHubAsset("app-foss-arm64-v8a-release.apk", "https://x/1"),
                GitHubAsset("app-github-arm64-v8a-debug.apk", "https://x/2"),
                GitHubAsset("app-github-arm64-v8a-release.apk", "https://x/3"),
                GitHubAsset("app-github-universal-release.apk", "https://x/4"),
            )
        assertThat(selectApk(assets, listOf("arm64-v8a"))?.name).isEqualTo("app-github-arm64-v8a-release.apk")
        assertThat(selectApk(assets, listOf("x86_64"))?.name).isEqualTo("app-github-universal-release.apk")
    }

    @Test
    fun `detects GitHub API rate limits accurately`() {
        assertThat(inspectRateLimit(429, null, "1700000000").isRateLimited).isTrue()
        assertThat(inspectRateLimit(403, "0", "1700000000").isRateLimited).isTrue()
        assertThat(inspectRateLimit(403, "59", "1700000000").isRateLimited).isFalse()
        assertThat(inspectRateLimit(503, "0", null).isRateLimited).isFalse()
    }

    @Test
    fun `paused download maps cleanly to UpdateStage Paused`() {
        val stage = updateStage(UpdateDownload.Paused(0.45f, 45L, 100L), canInstall = true, install = InstallPhase.Idle)
        assertThat(stage).isEqualTo(UpdateStage.Paused(0.45f, 45L, 100L))
    }

    @Test
    fun `github release skips drafts and prereleases on stable`() {
        val draft = GitHubRelease(tagName = "v9.0.0", draft = true)
        val pre = GitHubRelease(tagName = "v9.0.0-beta.1", prerelease = true)
        assertThat(draft.toAppReleaseIfNewer("3.3.0", listOf("arm64-v8a"), UpdateChannel.STABLE)).isNull()
        assertThat(pre.toAppReleaseIfNewer("3.3.0", listOf("arm64-v8a"), UpdateChannel.STABLE)).isNull()
        assertThat(pre.toAppReleaseIfNewer("3.3.0", listOf("arm64-v8a"), UpdateChannel.BETA)?.isPrerelease).isTrue()
    }
}
