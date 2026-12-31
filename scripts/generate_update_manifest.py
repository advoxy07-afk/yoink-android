#!/usr/bin/env python3
"""Generate SHA256SUMS.txt and update-manifest.json (schema v1) for a Yoink GitHub Release.

Uses Python standard library only so it runs identically on CI runners and developer machines.
Never fabricates checksums or sizes: every hash and byte count is computed from the actual APK files.
"""

from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import pathlib
import re
import sys

SCHEMA_VERSION = 1
KNOWN_ABIS = ("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
VALID_CHANNELS = ("stable", "beta", "dev")


def sha256_file(path: pathlib.Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        while chunk := f.read(1024 * 1024):
            h.update(chunk)
    return h.hexdigest()


def detect_flavor(name: str) -> str:
    low = name.lower()
    if "foss" in low:
        return "foss"
    return "github"


def detect_abi(name: str) -> str:
    low = name.lower()
    for abi in KNOWN_ABIS:
        if abi in low:
            return abi
    return "universal"


def validate_semver(version: str, channel: str) -> None:
    clean = version.lstrip("v")
    if channel == "stable":
        if not re.fullmatch(r"\d+\.\d+\.\d+", clean):
            raise ValueError(f"Stable version '{version}' must be strict semver X.Y.Z")
    else:
        if not re.fullmatch(r"\d+\.\d+\.\d+(?:-[A-Za-z0-9.]+)?", clean):
            raise ValueError(f"Version '{version}' is not valid semver")


def build_manifest(
    *,
    repo: str,
    tag: str,
    version_name: str,
    version_code: int,
    channel: str,
    title: str,
    min_sdk: int,
    release_notes: str,
    apk_paths: list[pathlib.Path],
    published_at: str | None = None,
    allow_debug: bool = False,
) -> tuple[dict, str]:
    if channel not in VALID_CHANNELS:
        raise ValueError(f"Invalid channel '{channel}'; expected one of {VALID_CHANNELS}")
    if version_code <= 0:
        raise ValueError(f"version_code must be positive, got {version_code}")
    validate_semver(version_name, channel)
    if not apk_paths:
        raise ValueError("No APK files supplied for release manifest")

    assets = []
    checksum_lines = []
    for apk in sorted(apk_paths, key=lambda p: p.name):
        if not apk.is_file():
            raise FileNotFoundError(f"APK file not found: {apk}")
        if not apk.name.lower().endswith(".apk"):
            raise ValueError(f"Refusing non-APK asset: {apk.name}")
        if not allow_debug and "debug" in apk.name.lower():
            raise ValueError(f"Refusing debug APK in {channel} release manifest: {apk.name}")

        digest = sha256_file(apk)
        size_bytes = apk.stat().st_size
        if size_bytes <= 0:
            raise ValueError(f"APK file is empty: {apk.name}")

        download_url = f"https://github.com/{repo}/releases/download/{tag}/{apk.name}"
        assets.append(
            {
                "name": apk.name,
                "flavor": detect_flavor(apk.name),
                "abi": detect_abi(apk.name),
                "url": download_url,
                "sizeBytes": size_bytes,
                "sha256": digest,
            }
        )
        checksum_lines.append(f"{digest}  {apk.name}")

    ts = published_at or dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    manifest = {
        "schemaVersion": SCHEMA_VERSION,
        "channel": channel,
        "tagName": tag,
        "versionName": version_name.lstrip("v"),
        "versionCode": version_code,
        "title": title,
        "publishedAt": ts,
        "minSdk": min_sdk,
        "prerelease": channel != "stable",
        "pageUrl": f"https://github.com/{repo}/releases/tag/{tag}",
        "releaseNotes": release_notes,
        "assets": assets,
    }
    return manifest, "\n".join(checksum_lines) + "\n"


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Generate Yoink update-manifest.json and SHA256SUMS.txt")
    parser.add_argument("--repo", required=True, help="GitHub repository owner/name")
    parser.add_argument("--tag", required=True, help="Release tag, e.g. v3.3.0")
    parser.add_argument("--version-name", required=True, help="Version name, e.g. 3.3.0")
    parser.add_argument("--version-code", required=True, type=int, help="Monotonic integer versionCode")
    parser.add_argument("--channel", required=True, choices=VALID_CHANNELS)
    parser.add_argument("--title", required=True, help="Human-readable release title")
    parser.add_argument("--min-sdk", type=int, default=26)
    parser.add_argument("--notes-file", type=pathlib.Path, help="Path to Markdown release notes file")
    parser.add_argument("--out-dir", required=True, type=pathlib.Path, help="Output directory")
    parser.add_argument("--manifest-name", default="update-manifest.json")
    parser.add_argument("--allow-debug", action="store_true", help="Allow debug APKs (tests only)")
    parser.add_argument("apks", nargs="+", type=pathlib.Path, help="APK files to include")
    args = parser.parse_args(argv)

    notes = args.notes_file.read_text(encoding="utf-8") if args.notes_file and args.notes_file.exists() else ""
    manifest, checksums = build_manifest(
        repo=args.repo,
        tag=args.tag,
        version_name=args.version_name,
        version_code=args.version_code,
        channel=args.channel,
        title=args.title,
        min_sdk=args.min_sdk,
        release_notes=notes,
        apk_paths=args.apks,
        allow_debug=args.allow_debug,
    )

    args.out_dir.mkdir(parents=True, exist_ok=True)
    manifest_path = args.out_dir / args.manifest_name
    sums_path = args.out_dir / "SHA256SUMS.txt"
    manifest_path.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    sums_path.write_text(checksums, encoding="utf-8")
    print(f"Wrote {manifest_path} ({len(manifest['assets'])} assets) and {sums_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
