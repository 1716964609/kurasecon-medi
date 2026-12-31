"""リリース物の作成、検査、展開と、current の向け先"""

import hashlib
import json
import os
import re
import shutil
import tarfile
import tempfile

from pathlib import Path, PurePosixPath

from app import ARTIFACT, MANIFEST, require, require_sha, valid_sha
from state import sync_directory

MAX_FILES = 100_000
MAX_BYTES = 1024 ** 3
MIGRATION = re.compile(r"V(\d+)__\w+\.sql")


def sha256(path):
    digest = hashlib.sha256()
    with Path(path).open("rb") as file:
        for chunk in iter(lambda: file.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def last_migration(directory):
    numbers = [int(match.group(1)) for match in map(MIGRATION.fullmatch, os.listdir(directory)) if match]
    require(bool(numbers), "マイグレーションがありません")
    return max(numbers)


def create_manifest(directory, sha, schema_version):
    require_sha(sha)
    directory = Path(directory)
    manifest = {
        "version": 1,
        "sha": sha,
        "artifact_sha256": sha256(directory / ARTIFACT),
        "schema_version": schema_version,
        "run_id": os.environ.get("GITHUB_RUN_ID", "manual"),
    }
    (directory / MANIFEST).write_text(json.dumps(manifest, indent=2) + "\n")
    return verify(directory, sha)


def read_manifest(path, sha):
    path = Path(path)
    require(path.is_file() and not path.is_symlink() and path.stat().st_size <= 16384, "manifest が正しくありません")
    manifest = json.loads(path.read_text())
    require(isinstance(manifest, dict) and manifest.get("version") == 1, "知らない形の manifest です")
    require(manifest.get("sha") == sha, "manifest の SHA が違います")
    require(valid_sha(manifest.get("artifact_sha256"), 64), "manifest の SHA-256 が正しくありません")
    require(type(manifest.get("schema_version")) is int, "マイグレーションの番号がありません")
    return manifest


def verify(directory, sha):
    require_sha(sha)
    directory = Path(directory)
    manifest = read_manifest(directory / MANIFEST, sha)
    artifact = directory / ARTIFACT
    require(artifact.is_file() and not artifact.is_symlink(), "リリース物がありません")
    require(sha256(artifact) == manifest["artifact_sha256"], "リリース物の SHA-256 が違います")
    return manifest


def extract(archive, destination):
    """展開先の外に出るもの、重なるもの、特別なファイルを断る"""
    destination = Path(destination)
    destination.mkdir(mode=0o755)
    root = destination.resolve()
    with tarfile.open(archive, "r:gz") as tar:
        entries, total = {}, 0
        for member in tar:
            path = PurePosixPath(member.name)
            require(not path.is_absolute() and ".." not in path.parts and "\\" not in member.name, f"危ない場所です：{member.name}")
            if not path.parts:
                require(member.isdir(), "一番上がフォルダではありません")
                continue
            require(path not in entries, f"同じ名前が二つあります：{path}")
            require(member.isdir() or member.isfile() or member.issym(), f"使えない種類です：{path}")
            entries[path] = member
            total += member.size if member.isfile() else 0
            require(len(entries) <= MAX_FILES and total <= MAX_BYTES, "リリース物が大きすぎます")
        for path in entries:
            for parent in path.parents:
                require(parent not in entries or entries[parent].isdir(), f"フォルダではないものの中にあります：{path}")
        for path, member in entries.items():
            target = root.joinpath(*path.parts)
            if member.isdir():
                target.mkdir(parents=True, exist_ok=True)
            elif member.isfile():
                target.parent.mkdir(parents=True, exist_ok=True)
                with tar.extractfile(member) as source, target.open("xb") as output:
                    shutil.copyfileobj(source, output)
                target.chmod(0o755 if member.mode & 0o111 else 0o644)
        # リンクは、すべてのファイルを書いた後に作る
        links = [(root.joinpath(*path.parts), member.linkname) for path, member in entries.items() if member.issym()]
        for target, link in links:
            require(bool(link) and not PurePosixPath(link).is_absolute(), f"危ないリンクです：{target}")
            target.parent.mkdir(parents=True, exist_ok=True)
            os.symlink(link, target)
        for target, _ in links:
            require(target.resolve(strict=True).is_relative_to(root), f"外を指すリンクです：{target}")
    for directory, _, files in os.walk(root):
        os.chmod(directory, 0o755)
        for name in files:
            path = Path(directory) / name
            if not path.is_symlink():
                with path.open("rb") as file:
                    os.fsync(file.fileno())


def check_release(app, sha):
    require_sha(sha)
    release = app.releases / sha
    require(release.is_dir() and not release.is_symlink(), f"展開した版がありません：{sha}")
    for name in app.required_files:
        require((release / name).is_file() and not (release / name).is_symlink(), f"版に {name} がありません")
    return read_manifest(release / MANIFEST, sha)


def stage(app, source, sha):
    """取ってきたものを、版の場所に置く。まだ使い始めない"""
    source = Path(source)
    manifest = verify(source, sha)
    destination = app.releases / sha
    if os.path.lexists(destination):
        require(check_release(app, sha) == manifest, "同じ番号で、中身の違う版があります")
        return manifest
    require(shutil.disk_usage(app.releases).free > MAX_BYTES, "ディスクの空きが足りません")
    with tempfile.TemporaryDirectory(prefix=".staging-", dir=app.releases) as temporary:
        staged = Path(temporary) / "release"
        extract(source / ARTIFACT, staged)
        shutil.copyfile(source / MANIFEST, staged / MANIFEST)
        os.rename(staged, destination)
    sync_directory(app.releases)
    return check_release(app, sha)


def current(app):
    """使っている版。まだなければ None"""
    link = app.root / "current"
    if not os.path.lexists(link):
        return None
    require(link.is_symlink(), "current がリンクではありません")
    match = re.fullmatch(r"releases/([0-9a-f]{40})", os.readlink(link))
    require(match is not None, "current の向け先が正しくありません")
    return match.group(1)


def switch(app, sha):
    check_release(app, sha)
    with tempfile.TemporaryDirectory(prefix=".switch-", dir=app.root) as temporary:
        link = Path(temporary) / "current"
        link.symlink_to(f"releases/{sha}")
        os.replace(link, app.root / "current")
    sync_directory(app.root)


def forget(app):
    """最初の版が動かなかったとき、使っている版がない状態に戻す"""
    (app.root / "current").unlink(missing_ok=True)
    sync_directory(app.root)


def remove_old(app, keep):
    """使っている版と、すぐ前の版を残して消す。もっと前の版は、S3 から取り直せる（NFR-045）"""
    for path in app.releases.iterdir():
        if valid_sha(path.name) and path.name not in keep:
            shutil.rmtree(path)
