"""ソフトごとの設定と、置き場所の決まり。サーバーの Python 3.9 で動くように書く"""

import json
import os
import re

from pathlib import Path

DIRECTORY = Path(__file__).resolve().parent
REGION = "ap-northeast-1"
ARTIFACT = "release.tar.gz"
MANIFEST = "manifest.json"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def valid_sha(value, length=40):
    return isinstance(value, str) and re.fullmatch(r"[0-9a-f]{%d}" % length, value) is not None


def require_sha(value):
    require(valid_sha(value), "コミットの SHA が正しくありません")


class App:
    """1 つのソフト。root と state は、テストで差し替える"""

    def __init__(self, name, root=None, state=None):
        require(re.fullmatch(r"[a-z][a-z0-9]{1,15}", name) is not None, "ソフトの名前が正しくありません")
        settings = json.loads((DIRECTORY / "apps" / f"{name}.json").read_text())
        require(settings["name"] == name, "設定ファイルの名前が違います")
        self.name = name
        self.units = settings["units"]
        self.ready = settings["ready"]
        self.database = settings["database"]
        self.required_files = settings["required_files"]
        self.root = Path(root or f"/opt/kurasecon/{name}")
        self.state = Path(state or f"/var/lib/kurasecon/{name}")
        self.closed = Path(os.environ.get("KURASECON_RUN", "/run/kurasecon")) / f"{name}.closed"

    @property
    def releases(self):
        return self.root / "releases"

    def key(self, sha, filename):
        return f"{self.name}/releases/{sha}/{filename}"

    @property
    def lock_key(self):
        return f"{self.name}/lock.json"
