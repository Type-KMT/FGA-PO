"""Conservative structural checks for this repository's fixed CI layout.

This is a regression check, not a general-purpose YAML security analyzer or a
replacement for review of pull-request diffs.
"""
from pathlib import Path
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
WORKFLOWS = ROOT / ".github" / "workflows"
RETIRED = {
    "ci.yml", "close-issues.yml", "pr-build-comment.yml",
    "publish-wiki.yml", "upload-translations.yml",
}
ACTIVE = "pr-build.yml"
ANDROID = "{http://schemas.android.com/apk/res/android}"
FORBIDDEN = {
    "android.permission.INTERNET",
    "android.permission.BIND_VPN_SERVICE",
    "android.permission.REQUEST_INSTALL_PACKAGES",
    "android.permission.QUERY_ALL_PACKAGES",
    "android.permission.WRITE_SECURE_SETTINGS",
    "android.permission.READ_LOGS",
}


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def validate_manifest(root):
    for element in root.iter():
        for attr in ("name", "permission"):
            name = element.get(ANDROID + attr)
            require(name not in FORBIDDEN, f"Forbidden permission: {name}")
        require(element.get(ANDROID + "name") != "android.net.VpnService",
                "VPN service declared")


def locked_uses(source):
    # Action-lock canonicalizes repo names and strips subpaths.
    result = set()
    for match in re.finditer(r"^\s*- uses: ([^\s#]+)\s*$", source, re.M):
        action, sep, ref = match.group(1).partition("@")
        require(bool(sep and ref), "Invalid action ref")
        result.add("/".join(action.lower().split("/")[:2]) + "@" + ref)
    return result


def validate_workflows():
    actual = {p.name for p in WORKFLOWS.iterdir() if p.suffix in {".yaml", ".yml"}}
    require(actual == RETIRED | {ACTIVE}, f"Unexpected workflow files: {actual}")
    lock = (WORKFLOWS / "actions.lock").read_text()
    lock_header, _, lock_dependencies = lock.partition("\ndependencies:\n")
    locked = {}
    current = None
    for line in lock_header.splitlines():
        match = re.fullmatch(r"    '\.github/workflows/([^']+)':", line)
        if match:
            current = match.group(1)
            locked[current] = set()
        match = re.fullmatch(r"        - '([^']+)'", line)
        if match and current:
            locked[current].add(match.group(1))
    require(set(locked) == actual, "Workflow lock coverage differs")
    for name in sorted(actual):
        source = (WORKFLOWS / name).read_text()
        require(locked_uses(source) == locked[name], f"{name}: changed action lock refs")
        for ref in locked[name]:
            match = re.search(rf"^    '{re.escape(ref)}':\n(.*?)(?=^    '|\Z)",
                              lock_dependencies, re.S | re.M)
            require(match and re.search(r"commit: 'sha1-[0-9a-f]{40}'", match.group(1)),
                    f"{name}: missing pinned dependency {ref}")
        # No external-service credentials or write-scope workflow configuration.
        require("secrets." not in source and "pull_request_target:" not in source
                and "workflow_run:" not in source, f"{name}: sensitive trigger/secret")
        require(not re.search(r":\s*write\s*$|write-all", source, re.M),
                f"{name}: write permissions")
        if name in RETIRED:
            body = "\n".join(line for line in source.splitlines() if not line.startswith("#"))
            require(re.fullmatch(
                r"name: Retired upstream [\w-]+\n\non:\n  workflow_dispatch:\n\n"
                r"permissions: \{\}\n\njobs:\n  retired:\n"
                r"    if: \$\{\{ false \}\}\n    runs-on: ubuntu-latest\n"
                r"    steps:\n(?:      - uses: [^\n]+\n?)+", body
            ), f"{name}: retired workflow is no longer inert")
        else:
            retired, sep, active = source.partition("\n  build:\n")
            require(bool(sep) and "    if: ${{ false }}" in retired
                    and not locked_uses(active) and "    steps:" in active,
                    "Active CI must not execute any Action reference")
            require("name: FGA-PO verification\n" in source
                    and "branches: [main]" in source
                    and "contents: read" in source, "Unexpected active CI scope")

    for path in ROOT.glob("*/src/**/AndroidManifest.xml"):
        validate_manifest(ET.parse(path).getroot())


if __name__ == "__main__":
    validate_workflows()
    print("CI lock reference coverage, inactive legacy jobs and source manifest checks passed.")
