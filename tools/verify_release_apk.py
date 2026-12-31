"""Inspect an existing release candidate without signing, installing or uploading it."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import struct
import subprocess
from zipfile import ZipFile
import xml.etree.ElementTree as ET

from verify_ci_policy import ANDROID, require, validate_manifest

APP_ID = "io.github.typekmt.fga.po"


def tool(name):
    located = shutil.which(name)
    if located:
        return located
    sdk = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
    require(sdk, "Android SDK path unavailable")
    paths = (list(Path(sdk).glob(f"build-tools/*/{name}"))
             + list(Path(sdk).glob(f"cmdline-tools/*/bin/{name}")))
    paths = [p for p in paths if p.is_file() and os.access(p, os.X_OK)]
    require(paths, f"Required SDK tool not installed: {name}")
    return str(sorted(paths)[-1])


def has_signing_block(apk):
    # EOCD stores the central-directory offset. A v2/v3 signing block's
    # magic is exactly the 16 bytes before the directory.
    with apk.open("rb") as stream:
        size = apk.stat().st_size
        stream.seek(max(0, size - 22 - 65535))
        tail = stream.read()
        offset = tail.rfind(b"PK\x05\x06")
        require(offset >= 0 and offset + 22 <= len(tail), "Missing APK EOCD")
        comment_len = struct.unpack_from("<H", tail, offset + 20)[0]
        require(offset + 22 + comment_len == len(tail), "Invalid ZIP comment")
        directory = struct.unpack_from("<I", tail, offset + 16)[0]
        require(16 <= directory <= size and directory != 0xFFFFFFFF, "Invalid central-directory offset")
        stream.seek(directory - 16)
        return stream.read(16) == b"APK Sig Block 42"


def verify(apk):
    require(apk.is_file() and not apk.is_symlink(), "APK is not a regular file")
    with ZipFile(apk) as archive:
        names = archive.namelist()
        require(archive.testzip() is None and "AndroidManifest.xml" in names, "Corrupt APK")
        require(not any(re.fullmatch(r"META-INF/[^/]+\.(RSA|DSA|EC|SF)", name, re.I)
                        for name in names), "APK has v1 signing entries")
        abis = sorted({name.split("/")[1] for name in names
                       if re.fullmatch(r"lib/[^/]+/[^/]+\.so", name)})
    require(not has_signing_block(apk), "APK has v2/v3 signing block")
    command = subprocess.run([tool("apksigner"), "verify", "--verbose", str(apk)],
                             capture_output=True, text=True)
    output = command.stdout + command.stderr
    require(command.returncode == 1 and
            ("DOES NOT VERIFY" in output or "Missing META-INF/MANIFEST.MF" in output),
            "Expected an unsigned APK; apksigner result was unexpected")
    manifest = subprocess.check_output([tool("apkanalyzer"), "manifest", "print", str(apk)],
                                       text=True)
    root = ET.fromstring(manifest)
    require(root.get("package") == APP_ID, "Unexpected applicationId")
    validate_manifest(root)
    app = root.find("application")
    require(app is not None and app.get(ANDROID + "debuggable", "false") == "false",
            "Release must not be debuggable")
    for provider in app.findall("provider"):
        authorities = provider.get(ANDROID + "authorities", "").split(";")
        require(all(authority.startswith(APP_ID + ".") for authority in authorities),
                f"Unexpected content provider authority: {authorities}")
    code = root.get(ANDROID + "versionCode", "")
    require(code.isdigit() and 1 <= int(code) <= 2_100_000_000, "Invalid version code")
    with apk.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    permissions = sorted({node.get(ANDROID + "name") for node in root
                          if node.tag.startswith("uses-permission") and node.get(ANDROID + "name")})
    commit = subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()
    return "\n".join([
        "## Unsigned release validation (not distributed)", "",
        f"- Commit: `{commit}`",
        f"- SHA-256: `{digest}`",
        f"- File: `{apk.name}` ({apk.stat().st_size} bytes)",
        f"- applicationId: `{APP_ID}`",
        f"- versionCode: {code}",
        f"- versionName: {root.get(ANDROID + 'versionName')}",
        f"- ABIs: {', '.join(abis)}",
        "- debuggable: false; signing entries/block absent",
        "- Permissions: " + ", ".join(permissions),
        "", "Merged manifest (from APK):", "", "```xml", manifest, "```", "",
    ])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--report", type=Path)
    args = parser.parse_args()
    report = verify(args.apk)
    if args.report:
        args.report.write_text(report)
    print(report)
