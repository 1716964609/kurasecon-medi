"""見本のデータを、その日の日付で作り直す（計画の 7.4）。失敗したら、作り直す前の中身に戻す"""

import os
import pwd
import shutil
import sys

from pathlib import Path

import releases
import state
import transaction

from app import App
from server import Server, run

DATA = Path("/data/kurasecon")


def settings_of(name):
    lines = Path(f"/etc/kurasecon/{name}").read_text().splitlines()
    return dict(line.split("=", 1) for line in lines if "=" in line and not line.startswith("#"))


class Demo:
    def __init__(self, app, server):
        self.app, self.server = app, server
        self.folder = DATA / app.name / "app"
        self.kept_folder = DATA / app.name / "app.previous"
        self.kept_database = f"{app.database}_previous"
        self.owner = f"kurasecon-{app.name}"

    def set_aside(self):
        name = self.app.database
        self.server.sql(f"drop database if exists {self.kept_database} with (force)")
        self.server.sql(f"alter database {name} rename to {self.kept_database}")
        shutil.rmtree(self.kept_folder, ignore_errors=True)
        os.replace(self.folder, self.kept_folder)
        self.make_empty()

    def make_empty(self):
        self.server.sql(f"create database {self.app.database} owner {self.app.database}")
        self.folder.mkdir(mode=0o700)
        user = pwd.getpwnam(self.owner)
        os.chown(self.folder, user.pw_uid, user.pw_gid)

    def put_back(self):
        # 名前を変える前に止まったときは、いまのものがそのまま残っている
        if self.server.sql(f"select count(*) from pg_database where datname = '{self.kept_database}'") == "1":
            self.server.sql(f"drop database if exists {self.app.database} with (force)")
            self.server.sql(f"alter database {self.kept_database} rename to {self.app.database}")
        if self.kept_folder.is_dir():
            shutil.rmtree(self.folder, ignore_errors=True)
            os.replace(self.kept_folder, self.folder)

    def load(self):
        release = self.app.root / "current"
        environment = {
            "PATH": "/usr/sbin:/usr/bin:/sbin:/bin",
            "LANG": "C.UTF-8",
            **settings_of(f"{self.app.name}.env"),
            **settings_of(f"{self.app.name}-demo.env"),
            "KURASECON_DEMO_QUIET": "true",
            "KURASECON_LOCAL_DATA": str(self.folder),
        }
        as_owner = ["runuser", "-u", self.owner, "--"]
        java = ["java", "-Xmx256m", "-XX:+UseSerialGC", "-Duser.timezone=Asia/Tokyo", "-cp", "backend.jar:demo/*"]
        run(*as_owner, *java, "com.sunlightjetrans.kurasecon.medi.demo.MainKt", cwd=release / "backend", env=environment, timeout=600)
        run(*as_owner, "node", "scripts/demo-staff.mjs", cwd=release / "frontend", env=environment)

    def forget_kept(self):
        self.server.sql(f"drop database if exists {self.kept_database} with (force)")
        shutil.rmtree(self.kept_folder, ignore_errors=True)


def reset(app, server, demo):
    current = releases.current(app)
    unfinished = state.read(app.state)
    if current is None or (unfinished is not None and unfinished["phase"] not in state.FINISHED):
        transaction.log("RESET_SKIPPED")
        return 1
    server.close()

    def recreate():
        server.stop()
        demo.set_aside()
        demo.load()
        server.start()
        return server.wait_ready(current)

    if transaction.attempt(recreate):
        server.open()
        transaction.attempt(demo.forget_kept)
        transaction.log("RESET_SUCCEEDED")
        return 0

    def undo():
        server.stop()
        demo.put_back()
        server.start()
        return server.wait_ready(current)

    if transaction.attempt(undo):
        server.open()
        transaction.log("RESET_FAILED", data="previous")
        return 1
    transaction.log("RESET_FAILED", data="unknown")
    return transaction.NEEDS_HUMAN


if __name__ == "__main__":
    application = App(sys.argv[1])
    held = state.lock(application.state)
    operations = Server(application)
    sys.exit(reset(application, operations, Demo(application, operations)))
