"""サーバーに対して行うこと。テストでは、この型を差し替える"""

import json
import os
import re
import subprocess
import time
import urllib.error
import urllib.request

from pathlib import Path

from app import require

START_TIMEOUT = 180
HEALTHY_TIMES = 3
MAX_RESTARTS = 3
INTERVAL = 2


def run(*command, timeout=120, **options):
    return subprocess.run(command, check=True, text=True, timeout=timeout, **options)


class Server:
    def __init__(self, app):
        require(re.fullmatch(r"[a-z_]+", app.database) is not None, "データベースの名前が正しくありません")
        self.app = app
        self.dump = app.state / "before.dump"

    # 入口

    def close(self):
        """Nginx に「入れ替え中」を出させる"""
        self.app.closed.parent.mkdir(mode=0o755, exist_ok=True)
        self.app.closed.touch()

    def open(self):
        self.app.closed.unlink(missing_ok=True)

    # プログラム

    def stop(self):
        run("systemctl", "stop", *reversed(self.app.units))

    def start(self):
        for unit in self.app.units:
            run("systemctl", "reset-failed", unit)
            run("systemctl", "start", "--no-block", unit)

    def is_ready(self, sha):
        for url in self.app.ready:
            try:
                with urllib.request.urlopen(url, timeout=3) as response:
                    body = json.loads(response.read(4096))
            except (OSError, ValueError, urllib.error.URLError):
                return False
            if body.get("status") != "ready" or body.get("release") != sha:
                return False
        return True

    def has_given_up(self):
        """何度も落ちているなら、時間切れまで待たない"""
        for unit in self.app.units:
            shown = run("systemctl", "show", "--property=ActiveState,NRestarts", unit, stdout=subprocess.PIPE).stdout
            values = dict(line.split("=", 1) for line in shown.splitlines() if "=" in line)
            if values.get("ActiveState") == "failed" or int(values.get("NRestarts") or 0) >= MAX_RESTARTS:
                return True
        return False

    def wait_ready(self, sha):
        """続けて 3 回確かめる。起動してすぐ落ちるものを、準備完了と見なさない"""
        deadline, healthy = time.monotonic() + START_TIMEOUT, 0
        while time.monotonic() < deadline and not self.has_given_up():
            healthy = healthy + 1 if self.is_ready(sha) else 0
            if healthy == HEALTHY_TIMES:
                return True
            time.sleep(INTERVAL)
        return False

    # データベース

    def sql(self, statement, database="postgres"):
        command = ["runuser", "-u", "postgres", "--", "psql", "-XAtq", "-v", "ON_ERROR_STOP=1", "-d", database, "-c", statement]
        return run(*command, stdout=subprocess.PIPE).stdout.strip()

    def schema_version(self):
        """適用済みのマイグレーションの最後の番号。まだ一度も起動していなければ 0"""
        if self.sql("select to_regclass('public.flyway_schema_history')", self.app.database) == "":
            return 0
        return int(self.sql("select coalesce(max(version::int), 0) from flyway_schema_history where success", self.app.database))

    def back_up(self):
        """切り替える前の中身を書き出す。書き終わるまで、前の書き出しを消さない"""
        temporary = Path(f"{self.dump}.writing")
        with temporary.open("wb") as output:
            os.fchmod(output.fileno(), 0o600)
            run("runuser", "-u", "postgres", "--", "pg_dump", "-Fc", "-d", self.app.database, stdout=output, timeout=600)
            os.fsync(output.fileno())
        os.replace(temporary, self.dump)

    def restore(self):
        """別の名前で作り直してから、名前を入れ替える。途中で失敗しても、いまのものは残る"""
        name, building, failed = self.app.database, f"{self.app.database}_building", f"{self.app.database}_failed"
        self.sql(f"drop database if exists {building} with (force)")
        self.sql(f"create database {building} owner {name}")
        with self.dump.open("rb") as source:
            run("runuser", "-u", "postgres", "--", "pg_restore", "--exit-on-error", "-d", building, stdin=source, timeout=600)
        self.sql(f"drop database if exists {failed} with (force)")
        self.sql(f"alter database {name} rename to {failed}")
        self.sql(f"alter database {building} rename to {name}")
