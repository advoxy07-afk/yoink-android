import hashlib
import json
import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent.parent / "scripts"))
import generate_update_manifest as gum  # noqa: E402


class TestGenerateUpdateManifest(unittest.TestCase):
    def test_generates_manifest_and_checksums_with_real_hashes(self):
        with tempfile.TemporaryDirectory() as tmp:
            d = pathlib.Path(tmp)
            arm64 = d / "app-github-arm64-v8a-release.apk"
            foss = d / "app-foss-universal-release.apk"
            notes = d / "notes.md"
            arm64.write_bytes(b"fake-arm64-apk-bytes")
            foss.write_bytes(b"fake-foss-apk-bytes")
            notes.write_text("# Yoink 3.4.0\n\n## New features\n- Update Center\n", encoding="utf-8")

            rc = gum.main([
                "--repo", "advoxy07-afk/yoink-android",
                "--tag", "v3.4.0",
                "--version-name", "3.4.0",
                "--version-code", "340",
                "--channel", "stable",
                "--title", "Yoink 3.4.0",
                "--notes-file", str(notes),
                "--out-dir", str(d / "out"),
                str(arm64), str(foss),
            ])
            self.assertEqual(rc, 0)

            manifest = json.loads((d / "out" / "update-manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(manifest["schemaVersion"], 1)
            self.assertEqual(manifest["channel"], "stable")
            self.assertEqual(manifest["versionCode"], 340)
            self.assertFalse(manifest["prerelease"])
            self.assertEqual(len(manifest["assets"]), 2)

            by_name = {a["name"]: a for a in manifest["assets"]}
            self.assertEqual(by_name["app-github-arm64-v8a-release.apk"]["abi"], "arm64-v8a")
            self.assertEqual(by_name["app-github-arm64-v8a-release.apk"]["flavor"], "github")
            self.assertEqual(
                by_name["app-github-arm64-v8a-release.apk"]["sha256"],
                hashlib.sha256(b"fake-arm64-apk-bytes").hexdigest(),
            )
            self.assertEqual(by_name["app-foss-universal-release.apk"]["flavor"], "foss")
            self.assertEqual(by_name["app-foss-universal-release.apk"]["abi"], "universal")
            self.assertTrue(by_name["app-github-arm64-v8a-release.apk"]["url"].startswith("https://github.com/"))

            sums = (d / "out" / "SHA256SUMS.txt").read_text(encoding="utf-8")
            self.assertIn(hashlib.sha256(b"fake-arm64-apk-bytes").hexdigest() + "  app-github-arm64-v8a-release.apk", sums)

    def test_refuses_debug_apk_in_production_release(self):
        with tempfile.TemporaryDirectory() as tmp:
            apk = pathlib.Path(tmp) / "app-github-arm64-v8a-debug.apk"
            apk.write_bytes(b"debug")
            with self.assertRaisesRegex(ValueError, "debug APK"):
                gum.build_manifest(
                    repo="advoxy07-afk/yoink-android",
                    tag="v3.4.0",
                    version_name="3.4.0",
                    version_code=340,
                    channel="stable",
                    title="Yoink 3.4.0",
                    min_sdk=26,
                    release_notes="",
                    apk_paths=[apk],
                )

    def test_stable_rejects_prerelease_version(self):
        with tempfile.TemporaryDirectory() as tmp:
            apk = pathlib.Path(tmp) / "app-github-arm64-v8a-release.apk"
            apk.write_bytes(b"rel")
            with self.assertRaisesRegex(ValueError, "strict semver"):
                gum.build_manifest(
                    repo="advoxy07-afk/yoink-android",
                    tag="v3.4.0-beta.1",
                    version_name="3.4.0-beta.1",
                    version_code=340,
                    channel="stable",
                    title="Bad",
                    min_sdk=26,
                    release_notes="",
                    apk_paths=[apk],
                )

    def test_beta_allows_prerelease_and_marks_flag(self):
        with tempfile.TemporaryDirectory() as tmp:
            apk = pathlib.Path(tmp) / "app-github-arm64-v8a-release.apk"
            apk.write_bytes(b"beta")
            manifest, _ = gum.build_manifest(
                repo="advoxy07-afk/yoink-android",
                tag="v3.4.0-beta.1",
                version_name="3.4.0-beta.1",
                version_code=341,
                channel="beta",
                title="Yoink 3.4.0 Beta 1",
                min_sdk=26,
                release_notes="",
                apk_paths=[apk],
            )
            self.assertTrue(manifest["prerelease"])
            self.assertEqual(manifest["channel"], "beta")


if __name__ == "__main__":
    unittest.main()
