"""Prepare (never commit or push) a review branch for an upstream update."""
import argparse
from pathlib import Path
import re
import subprocess

ORIGIN = {
    "https://github.com/Type-KMT/FGA-PO",
    "https://github.com/Type-KMT/FGA-PO.git",
    "git@github.com:Type-KMT/FGA-PO.git",
}
UPSTREAM = {
    "https://github.com/Fate-Grand-Automata/FGA",
    "https://github.com/Fate-Grand-Automata/FGA.git",
    "git@github.com:Fate-Grand-Automata/FGA.git",
}
BASE_FILE = "docs/upstream-base.txt"


class Stop(Exception):
    pass


def require(condition, reason):
    if not condition:
        raise Stop(reason)


def git(repo, *args, check=True):
    result = subprocess.run(["git", "-C", str(repo), *args],
                            capture_output=True, text=True, errors="replace")
    if check and result.returncode:
        raise Stop(f"Git command failed: git {args[0]} (exit {result.returncode})")
    return result


def rev(repo, ref):
    value = git(repo, "rev-parse", "--verify", ref + "^{commit}").stdout.strip()
    require(re.fullmatch("[0-9a-f]{40}", value), f"Invalid commit: {ref}")
    return value


def clean(repo):
    require(not git(repo, "status", "--porcelain", "--untracked-files=all").stdout,
            "Worktree must be clean in an isolated clone.")
    for marker in ("MERGE_HEAD", "CHERRY_PICK_HEAD", "REVERT_HEAD", "rebase-merge", "rebase-apply"):
        path = git(repo, "rev-parse", "--git-path", marker).stdout.strip()
        require(not (repo / path).exists(), "Another Git operation is already in progress.")


def protected(path):
    # A conservative pause, not an assertion that every other path is safe.
    p = path.lower()
    name = Path(p).name
    return (name.startswith(("license", "licence", "notice", "copying"))
            or name in {".gitmodules", ".gitattributes", "libs.versions.toml"}
            or p.startswith((".github/", ".git/", "gradle/", "fastlane/", "tools/",
                         "docs/agents/", ".claude/", "gradlew", "gemfile"))
            or p.endswith(("androidmanifest.xml", ".gradle", ".gradle.kts",
                           "gradle.properties", "agents.md", ".jks", ".keystore", ".gpg"))
            or any(part in p for part in ("/accessibility/", "/root/", "/shizuku/", "/runner/",
                                          "/imaging/", "storageprovider.kt", "mainactivity.kt",
                                          "importexport.kt", "/prefs/", "/network/", "/api/")))


def prepare_local(repo, base_ref, latest_ref, remote_branch_present):
    """Receives already-fetched refs. No fetch/push/network within this function."""
    clean(repo)
    main = rev(repo, base_ref)
    latest = rev(repo, latest_ref)
    provenance = git(repo, "show", f"{main}:{BASE_FILE}", check=False)
    if provenance.returncode:
        if main == latest:
            return "No new upstream commits. Initial provenance is not yet available on main."
        raise Stop("Initial upstream provenance is not available on main; review it before syncing.")
    recorded = provenance.stdout.strip()
    require(re.fullmatch("[0-9a-f]{40}", recorded), "Invalid recorded upstream SHA")
    require(git(repo, "merge-base", "--is-ancestor", recorded, main, check=False).returncode == 0,
            "Recorded upstream is not an ancestor of main")
    require(git(repo, "merge-base", "--is-ancestor", recorded, latest, check=False).returncode == 0,
            "Upstream history changed; manual review required")
    if git(repo, "merge-base", "--is-ancestor", latest, main, check=False).returncode == 0:
        return "No new upstream commits."
    changed = git(repo, "diff", "--name-only", "--no-renames", "-z", recorded, latest).stdout.split("\0")
    sensitive = sorted(path for path in changed if path and protected(path))
    if sensitive:
        raise Stop("Security/build/workflow paths changed; review before any integration:\n" +
                   "\n".join(sensitive))
    branch = "upstream-sync/" + latest[:12]
    require(git(repo, "show-ref", "--verify", "--quiet", "refs/heads/" + branch,
                check=False).returncode == 1,
            f"Local branch {branch} is already present or could not be queried.")
    require(not remote_branch_present(branch), f"Existing remote branch {branch}; reuse its PR.")
    git(repo, "switch", "-c", branch, main)
    merge = git(repo, "merge", "--no-commit", "--no-ff", latest, check=False)
    if merge.returncode:
        # Preserve any conflicts and the branch. No automatic conflict resolution,
        # reset, cleanup, commit, push, or merge of remote branches.
        conflicts = git(repo, "diff", "--name-only", "--diff-filter=U").stdout.strip()
        raise Stop(f"Integration stopped on local {branch} (exit {merge.returncode}).\n"
                   f"Unmerged paths:\n{conflicts or '(none listed; inspect git status)'}")
    (repo / BASE_FILE).write_text(latest + "\n")
    git(repo, "add", BASE_FILE)
    return f"Prepared {branch} at {main}; upstream {latest}. Review and test before commit/PR."


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, default=Path.cwd())
    args = parser.parse_args()
    repo = args.repo.resolve()
    clean(repo)
    require(git(repo, "remote", "get-url", "origin").stdout.strip() in ORIGIN,
            "Expected Personal Order origin")
    require(git(repo, "remote", "get-url", "upstream").stdout.strip() in UPSTREAM,
            "Expected official FGA upstream (configure it explicitly)")
    git(repo, "fetch", "--no-tags", "origin", "refs/heads/main:refs/remotes/origin/main")
    git(repo, "fetch", "--no-tags", "upstream", "refs/heads/master:refs/remotes/upstream/master")

    def remote_branch_present(branch):
        result = git(repo, "ls-remote", "--exit-code", "--heads", "origin", "refs/heads/" + branch,
                     check=False)
        require(result.returncode in (0, 2), "Could not verify existing upstream-sync branch")
        return result.returncode == 0

    print(prepare_local(repo, "refs/remotes/origin/main", "refs/remotes/upstream/master",
                        remote_branch_present))


if __name__ == "__main__":
    try:
        main()
    except Stop as e:
        raise SystemExit(str(e))
