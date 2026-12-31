"""切り替えの途中の状態。途中で電源が落ちても、次に何をすればよいかが分かるように、ディスクに残す"""

import fcntl
import json
import os
import tempfile
import uuid

from datetime import datetime, timezone
from pathlib import Path

from app import require, require_sha

TRANSITIONS = {
    "PREPARING": {"SWITCHING", "FAILED_BEFORE_SWITCH"},
    "SWITCHING": {"VALIDATING", "ROLLING_BACK"},
    "VALIDATING": {"SUCCEEDED", "ROLLING_BACK"},
    "ROLLING_BACK": {"ROLLED_BACK", "ROLLBACK_FAILED"},
    "ROLLBACK_FAILED": {"ROLLING_BACK"},
    "FAILED_BEFORE_SWITCH": set(),
    "SUCCEEDED": set(),
    "ROLLED_BACK": set(),
}
FINISHED = {phase for phase, following in TRANSITIONS.items() if not following}


def now():
    return datetime.now(timezone.utc).isoformat()


def sync_directory(directory):
    descriptor = os.open(directory, os.O_RDONLY)
    try:
        os.fsync(descriptor)
    finally:
        os.close(descriptor)


def write_json(path, value):
    """書いている途中のファイルを、だれにも見せない"""
    path = Path(path)
    descriptor, name = tempfile.mkstemp(prefix=".writing-", dir=path.parent)
    temporary = Path(name)
    try:
        with os.fdopen(descriptor, "w") as file:
            json.dump(value, file, indent=2)
            file.write("\n")
            file.flush()
            os.fsync(file.fileno())
        os.replace(temporary, path)
        sync_directory(path.parent)
    finally:
        temporary.unlink(missing_ok=True)


def read(directory):
    """まだ一度も切り替えていなければ None"""
    path = Path(directory) / "state.json"
    if not os.path.lexists(path):
        return None
    require(path.is_file() and not path.is_symlink(), "状態のファイルが正しくありません")
    state = json.loads(path.read_text())
    require(state.get("phase") in TRANSITIONS, "知らない状態です")
    require_sha(state["target"])
    if state["previous"] is not None:
        require_sha(state["previous"])
    return state


def begin(directory, previous, target):
    directory = Path(directory)
    old = read(directory)
    if old is not None:
        require(old["phase"] in FINISHED, "前の切り替えが終わっていません")
        history = directory / "history"
        history.mkdir(mode=0o700, exist_ok=True)
        write_json(history / f"{old['id']}.json", old)
    state = {
        "id": uuid.uuid4().hex,
        "phase": "PREPARING",
        "previous": previous,
        "target": target,
        "schema_before": None,
        "started_at": now(),
        "updated_at": now(),
        "reason": "",
    }
    write_json(directory / "state.json", state)
    return state


def move(directory, phase, reason="", **values):
    state = read(directory)
    require(state is not None and phase in TRANSITIONS[state["phase"]], f"{state and state['phase']} から {phase} には移れません")
    state.update(values, phase=phase, reason=reason, updated_at=now())
    write_json(Path(directory) / "state.json", state)
    return state


def lock(directory):
    """このサーバーの中で、同時に二つの切り替えをしない。プロセスが終わるまで持つ"""
    descriptor = os.open(Path(directory) / "lock", os.O_CREAT | os.O_RDWR | os.O_NOFOLLOW, 0o600)
    try:
        fcntl.flock(descriptor, fcntl.LOCK_EX | fcntl.LOCK_NB)
    except BlockingIOError:
        os.close(descriptor)
        raise ValueError("別の切り替えが動いています") from None
    return descriptor
