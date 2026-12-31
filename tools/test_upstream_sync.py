"""Synthetic, network-free sync regression tests."""
from pathlib import Path
import subprocess
import tempfile
import unittest

from prepare_upstream_sync import BASE_FILE, Stop, prepare_local


def git(repo, *args):
    return subprocess.check_output(["git", "-C", str(repo), *args],
                                   stderr=subprocess.STDOUT, text=True).strip()


class SyncTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.repo = Path(self.tmp.name)
        git(self.repo, "init", "-b", "upstream")
        git(self.repo, "config", "user.name", "Synthetic Test")
        git(self.repo, "config", "user.email", "test@localhost")
        (self.repo / "feature.txt").write_text("upstream original\n")
        self.commit("upstream")
        self.base = git(self.repo, "rev-parse", "HEAD")
        git(self.repo, "switch", "-c", "main")
        (self.repo / "docs").mkdir()
        (self.repo / BASE_FILE).write_text(self.base + "\n")
        self.commit("fork provenance")
        self.main = git(self.repo, "rev-parse", "HEAD")

    def commit(self, message):
        git(self.repo, "add", "-A")
        git(self.repo, "commit", "-m", message)

    def change(self, name="new.txt", content="change\n"):
        git(self.repo, "switch", "upstream")
        path = self.repo / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content)
        self.commit("new upstream")
        git(self.repo, "switch", "main")

    def plan(self, present=False):
        return prepare_local(self.repo, "main", "upstream", lambda _: present)

    def test_no_changes(self):
        self.assertEqual(self.plan(), "No new upstream commits.")
        self.assertEqual(git(self.repo, "branch", "--show-current"), "main")

    def test_initial_fork_matches_upstream_without_provenance(self):
        git(self.repo, "branch", "initial-main", self.base)
        self.assertEqual(
            prepare_local(self.repo, "initial-main", "upstream", lambda _: False),
            "No new upstream commits. Initial provenance is not yet available on main.",
        )
        self.assertEqual(git(self.repo, "branch", "--show-current"), "main")
        self.assertEqual(git(self.repo, "rev-parse", "initial-main"), self.base)

    def test_initial_fork_with_new_upstream_requires_provenance(self):
        git(self.repo, "branch", "initial-main", self.base)
        self.change()
        with self.assertRaisesRegex(Stop, "Initial upstream provenance"):
            prepare_local(self.repo, "initial-main", "upstream", lambda _: False)
        self.assertEqual(git(self.repo, "branch", "--show-current"), "main")
        self.assertEqual(git(self.repo, "rev-parse", "initial-main"), self.base)

    def test_prepare_uncommitted_local_merge(self):
        self.change()
        latest = git(self.repo, "rev-parse", "upstream")
        self.assertIn("Prepared upstream-sync/", self.plan())
        self.assertEqual(git(self.repo, "rev-parse", "HEAD"), self.main)
        self.assertEqual(git(self.repo, "rev-parse", "MERGE_HEAD"), latest)
        self.assertEqual((self.repo / BASE_FILE).read_text().strip(), latest)
        self.assertEqual(git(self.repo, "rev-parse", "main"), self.main)

    def test_duplicate_remote(self):
        self.change()
        with self.assertRaisesRegex(Stop, "Existing remote"):
            self.plan(present=True)
        self.assertEqual(git(self.repo, "branch", "--show-current"), "main")

    def test_duplicate_local(self):
        self.change()
        git(self.repo, "branch", "upstream-sync/" + git(self.repo, "rev-parse", "upstream")[:12])
        with self.assertRaisesRegex(Stop, "Local branch"):
            self.plan()

    def test_review_sensitive(self):
        self.change(".github/workflows/ci.yml")
        with self.assertRaisesRegex(Stop, "review before"):
            self.plan()
        self.assertEqual(git(self.repo, "branch", "--show-current"), "main")

    def test_license_change_requires_review(self):
        self.change("docs/NOTICE.txt")
        with self.assertRaisesRegex(Stop, "review before"):
            self.plan()
        self.assertEqual(git(self.repo, "branch", "--show-current"), "main")

    def test_gitmodule_change_requires_review(self):
        self.change(".gitmodules")
        with self.assertRaisesRegex(Stop, "review before"):
            self.plan()
        self.assertEqual(git(self.repo, "branch", "--show-current"), "main")

    def test_conflict_preserved(self):
        (self.repo / "feature.txt").write_text("fork modification\n")
        self.commit("fork change")
        main = git(self.repo, "rev-parse", "main")
        self.change("feature.txt", "upstream changed differently\n")
        with self.assertRaisesRegex(Stop, "Integration stopped"):
            self.plan()
        self.assertTrue(git(self.repo, "branch", "--show-current").startswith("upstream-sync/"))
        self.assertIn("feature.txt", git(self.repo, "diff", "--name-only", "--diff-filter=U"))
        self.assertEqual(git(self.repo, "rev-parse", "main"), main)

    def test_dirty_stops(self):
        (self.repo / "local-note").write_text("preserve me")
        with self.assertRaisesRegex(Stop, "clean"):
            self.plan()
        self.assertEqual((self.repo / "local-note").read_text(), "preserve me")


if __name__ == "__main__":
    unittest.main()
