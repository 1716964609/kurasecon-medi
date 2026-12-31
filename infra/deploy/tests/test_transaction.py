"""切り替えとロールバック。サーバーへの操作だけを、記録するものに差し替える"""

import json
import os
import sys
import tempfile
import unittest

from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import releases
import state
import transaction

from app import App

OLD, NEW = "a" * 40, "b" * 40


class Crash(BaseException):
    """電源が落ちたとき。後始末の処理も動かない"""


class FakeServer:
    """新しい版は、起動するとマイグレーションを 10 から 11 に進める"""

    def __init__(self, app):
        self.app, self.events = app, []
        self.version, self.dump, self.is_open, self.running = 10, None, True, True
        self.broken, self.crash_at = set(), None

    def step(self, name):
        self.events.append(name)
        if self.crash_at == name:
            self.crash_at = None
            raise Crash
        if name in self.broken:
            raise RuntimeError(name)

    def close(self):
        self.step("close"); self.is_open = False

    def open(self):
        self.step("open"); self.is_open = True

    def stop(self):
        self.step("stop"); self.running = False

    def start(self):
        release = releases.current(self.app)
        self.step(f"start {release[0]}")
        if release == NEW:
            self.version = max(self.version, 11)
        self.running = True

    def wait_ready(self, sha):
        self.step(f"ready {sha[0]}")
        return self.running and releases.current(self.app) == sha and f"unready {sha[0]}" not in self.broken

    def schema_version(self):
        return self.version

    def back_up(self):
        self.step("back_up"); self.dump = self.version

    def restore(self):
        self.step("restore"); self.version = self.dump


class TransactionTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        base = Path(temporary.name)
        os.environ["KURASECON_RUN"] = str(base / "run")
        self.app = App("medi", root=base / "app", state=base / "state")
        self.app.releases.mkdir(parents=True)
        self.app.state.mkdir()
        self.add(OLD, 10)
        self.add(NEW, 11)
        releases.switch(self.app, OLD)
        self.server = FakeServer(self.app)

    def add(self, sha, schema_version):
        for name in self.app.required_files:
            path = self.app.releases / sha / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text("test")
        manifest = {"version": 1, "sha": sha, "artifact_sha256": "c" * 64, "schema_version": schema_version, "run_id": "1"}
        (self.app.releases / sha / "manifest.json").write_text(json.dumps(manifest))

    def deploy(self):
        return transaction.deploy(self.app, self.server, NEW)

    def assert_serving(self, sha, version):
        self.assertEqual(releases.current(self.app), sha)
        self.assertEqual(self.server.version, version)
        self.assertTrue(self.server.is_open and self.server.running)
        self.assertIn(state.read(self.app.state)["phase"], state.FINISHED)

    def test_new_release_is_served(self):
        self.assertEqual(self.deploy(), 0)
        self.assert_serving(NEW, 11)
        self.assertLess(self.server.events.index("stop"), self.server.events.index("back_up"))
        self.assertLess(self.server.events.index("back_up"), self.server.events.index("start b"))

    def test_release_that_does_not_start_is_rolled_back(self):
        self.server.broken = {"start b"}
        self.assertEqual(self.deploy(), 20)
        self.assert_serving(OLD, 10)
        self.assertNotIn("restore", self.server.events)

    def test_release_that_never_becomes_ready_is_rolled_back_with_its_database(self):
        self.server.broken = {"unready b"}
        self.assertEqual(self.deploy(), 20)
        self.assert_serving(OLD, 10)
        self.assertIn("restore", self.server.events)

    def test_release_without_its_migration_is_rolled_back(self):
        self.add(NEW, 12)
        self.assertEqual(self.deploy(), 20)
        self.assert_serving(OLD, 10)

    def test_entrance_opens_only_after_the_release_is_ready(self):
        self.deploy()
        self.assertLess(self.server.events.index("ready b"), self.server.events.index("open"))
        self.assertLess(self.server.events.index("close"), self.server.events.index("stop"))

    def test_failed_backup_keeps_the_old_release(self):
        self.server.broken = {"back_up"}
        self.assertEqual(self.deploy(), 10)
        self.assert_serving(OLD, 10)

    def test_same_release_is_not_deployed_twice(self):
        self.deploy()
        self.server.events.clear()
        self.assertEqual(self.deploy(), 0)
        self.assertNotIn("stop", self.server.events)

    def test_going_back_by_hand_keeps_the_newer_database(self):
        self.deploy()
        self.add(OLD, 10)
        self.assertEqual(transaction.deploy(self.app, self.server, OLD), 0)
        self.assert_serving(OLD, 11)

    def test_failed_restore_needs_a_human_and_stays_closed(self):
        self.server.broken = {"unready b", "restore"}
        self.assertEqual(self.deploy(), 22)
        self.assertFalse(self.server.is_open)
        self.assertEqual(state.read(self.app.state)["phase"], "ROLLBACK_FAILED")
        self.assertEqual(self.deploy(), 22)

    def test_first_release_can_fail_without_a_previous_one(self):
        releases.forget(self.app)
        self.server.version, self.server.broken = 0, {"unready b"}
        self.assertEqual(self.deploy(), 20)
        self.assertIsNone(releases.current(self.app))
        self.assertFalse(self.server.is_open)
        self.server.broken = set()
        self.assertEqual(self.deploy(), 0)
        self.assert_serving(NEW, 11)

    def test_power_failure_at_any_step_ends_in_a_working_release(self):
        self.deploy()
        steps = list(dict.fromkeys(self.server.events))
        for step in steps:
            with self.subTest(step=step):
                self.setUp()
                self.server.crash_at = step
                with self.assertRaises(Crash):
                    self.deploy()
                self.server.running = False
                self.assertEqual(transaction.recover_before_start(self.app, self.server), 0)
                self.server.start()
                self.assertEqual(transaction.recover_after_start(self.app, self.server), 0)
                current = releases.current(self.app)
                self.assertIn(state.read(self.app.state)["phase"], state.FINISHED)
                self.assertEqual(self.server.version, 10 if current == OLD else 11)

    def test_power_failure_during_a_rollback_is_recovered(self):
        for step in ("restore", "start a", "ready a", "open"):
            with self.subTest(step=step):
                self.setUp()
                self.server.broken, self.server.crash_at = {"unready b"}, step
                with self.assertRaises(Crash):
                    self.deploy()
                self.server.running = False
                self.assertEqual(transaction.recover_before_start(self.app, self.server), 0)
                self.server.start()
                self.assertEqual(transaction.recover_after_start(self.app, self.server), 0)
                self.assertEqual((releases.current(self.app), self.server.version), (OLD, 10))


if __name__ == "__main__":
    unittest.main()
