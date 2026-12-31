"""サーバーの入口。SSM から SHA を受け取り、自分で S3 から取り、検査し、切り替える"""

import json
import os
import platform
import re
import subprocess
import sys
import tempfile

from pathlib import Path

import releases
import s3
import state
import transaction

from app import App, require, require_sha
from server import Server

SETTINGS = Path("/etc/kurasecon/server.json")
DATA = "/data"


def bucket_name():
    """サーバーごとの値は、bootstrap.sh が書いたファイルにある"""
    information = SETTINGS.stat()
    require(information.st_uid == 0 and not information.st_mode & 0o022, "設定ファイルを、root 以外が書き換えられます")
    settings = json.loads(SETTINGS.read_text())
    mounted = subprocess.run(["findmnt", "-rno", "UUID", "--mountpoint", DATA], text=True, stdout=subprocess.PIPE).stdout.strip()
    require(mounted != "" and mounted == settings["data_uuid"], "データ用のディスクがマウントされていません")
    return settings["bucket"]


def main(name, sha):
    require(os.geteuid() == 0, "root で実行してください")
    require(platform.machine() in ("aarch64", "arm64"), "arm64 のサーバーではありません")
    require_sha(sha)
    app = App(name)
    held = state.lock(app.state)
    try:
        bucket = bucket_name()
        with tempfile.TemporaryDirectory(prefix=".download-", dir=app.root) as directory:
            s3.download(app, bucket, sha, directory)
            transaction.log("DOWNLOADED", release=sha)
            releases.stage(app, directory, sha)
        transaction.log("STAGED", release=sha)
    except Exception as error:
        transaction.log("REJECTED_BEFORE_SWITCH", error=type(error).__name__)
        print(re.sub(r"[0-9]{12}", "************", str(error)), file=sys.stderr)
        return transaction.FAILED_BEFORE_SWITCH
    code = transaction.deploy(app, Server(app), sha)
    os.close(held)
    return code


if __name__ == "__main__":
    sys.exit(main(*sys.argv[1:3]))
