"""リリース物の検査と展開"""

import io
import json
import os
import sys
import tarfile
import tempfile
import unittest

from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import release
import releases

from app import App

SHA = "d" * 40


class ReleasesTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.base = Path(temporary.name)
        self.app = App("medi", root=self.base / "app", state=self.base / "state")
        self.app.releases.mkdir(parents=True)
        self.source = self.base / "source"
        self.source.mkdir()

    def pack(self, *extra, files=None):
        with tarfile.open(self.source / "release.tar.gz", "w:gz") as tar:
            for name in files or self.app.required_files:
                self.add(tar, tarfile.TarInfo(name), b"test")
            for member in extra:
                self.add(tar, member, b"x" if member.isfile() else b"")
        releases.create_manifest(self.source, SHA, 90)

    @staticmethod
    def add(tar, member, content):
        member.size = len(content)
        tar.addfile(member, io.BytesIO(content))

    def link(self, name, target):
        member = tarfile.TarInfo(name)
        member.type, member.linkname = tarfile.SYMTYPE, target
        return member

    def assert_rejected(self):
        with self.assertRaises((ValueError, OSError)):
            releases.stage(self.app, self.source, SHA)
        self.assertEqual(os.listdir(self.app.releases), [])

    def test_verified_release_is_staged_without_being_used(self):
        self.pack(self.link("frontend/link.js", "server.js"))
        self.assertEqual(releases.stage(self.app, self.source, SHA)["schema_version"], 90)
        self.assertTrue((self.app.releases / SHA / "frontend/link.js").is_symlink())
        self.assertIsNone(releases.current(self.app))
        releases.stage(self.app, self.source, SHA)

    def test_changed_artifact_is_rejected(self):
        self.pack()
        with (self.source / "release.tar.gz").open("ab") as file:
            file.write(b"x")
        self.assert_rejected()

    def test_manifest_of_another_release_is_rejected(self):
        self.pack()
        manifest = json.loads((self.source / "manifest.json").read_text())
        (self.source / "manifest.json").write_text(json.dumps({**manifest, "sha": "e" * 40}))
        self.assert_rejected()

    def test_release_without_a_required_file_is_rejected(self):
        self.pack(files=["release.env"])
        with self.assertRaises(ValueError):
            releases.stage(self.app, self.source, SHA)
        with self.assertRaises(ValueError):
            releases.switch(self.app, SHA)

    def test_paths_outside_the_release_are_rejected(self):
        for member in (tarfile.TarInfo("../outside"), tarfile.TarInfo("/etc/outside"), self.link("escape", "../../../etc"), self.link("absolute", "/etc/passwd")):
            with self.subTest(member.name):
                self.pack(member)
                self.assert_rejected()

    def test_last_migration_is_read_as_a_number(self):
        for name in ("V9__a.sql", "V10__b.sql", "V2__c.sql", "readme.md"):
            (self.source / name).touch()
        self.assertEqual(releases.last_migration(self.source), 10)

    def test_old_releases_are_removed_except_the_previous_one(self):
        for letter in "abc":
            (self.app.releases / (letter * 40)).mkdir()
        releases.remove_old(self.app, {"a" * 40, "b" * 40})
        self.assertEqual(sorted(os.listdir(self.app.releases)), ["a" * 40, "b" * 40])


class OutcomeTest(unittest.TestCase):
    """サーバーの返事の読み方。分からないときは、成功とも失敗とも決めつけない"""

    def outcome(self, status, code=-1, output=""):
        return release.outcome({"Status": status, "ResponseCode": code, "StandardOutputContent": output}, SHA)

    def test_outcomes(self):
        done = f"2027-01-01T00:00:00+00:00 DEPLOYMENT_SUCCEEDED release={SHA}\n"
        self.assertIsNone(self.outcome("InProgress"))
        self.assertEqual(self.outcome("Success", 0, done), 0)
        self.assertEqual(self.outcome("Success", 0, "ほかの出力"), 22)
        self.assertEqual(self.outcome("Failed", 10), 10)
        self.assertEqual(self.outcome("Failed", 20), 20)
        self.assertEqual(self.outcome("Failed", 1), 22)
        self.assertEqual(self.outcome("TimedOut"), 22)

    def test_lock_is_kept_when_the_result_is_unknown(self):
        environment = {"RELEASE_BUCKET": "b", "INSTANCE_ID": "i-0123456789abcdef0", "DEPLOY_DOCUMENT": "d", "GITHUB_STEP_SUMMARY": ""}
        for result, released in ((0, True), (10, True), (20, True), (22, False)):
            with self.subTest(result), mock.patch.dict(os.environ, environment), mock.patch("s3.acquire_lock", return_value="tag"), \
                    mock.patch("release.order", return_value=result), mock.patch("s3.release_lock") as release_lock:
                self.assertEqual(release.deploy(App("medi"), SHA), result)
                self.assertEqual(release_lock.called, released)


if __name__ == "__main__":
    unittest.main()
