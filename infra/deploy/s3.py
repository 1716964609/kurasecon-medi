"""S3 の読み書き。リリース物は、一度置いたら上書きしない"""

import json
import os
import re
import subprocess
import tempfile
import uuid

from pathlib import Path

import releases

from app import ARTIFACT, MANIFEST, REGION, require, require_sha
from state import now

# IPv6 だけのサーバーからも使える入口
ENDPOINT = f"https://s3.dualstack.{REGION}.amazonaws.com"
LIMITS = {MANIFEST: 16384, ARTIFACT: 512 * 1024 ** 2}


def aws(*arguments):
    command = ["aws", "--region", REGION, "--endpoint-url", ENDPOINT, "--output", "json", "s3api", *arguments]
    environment = {**os.environ, "AWS_PAGER": "", "AWS_RETRY_MODE": "standard", "AWS_MAX_ATTEMPTS": "3"}
    output = subprocess.run(command, check=True, text=True, stdout=subprocess.PIPE, timeout=600, env=environment).stdout
    return json.loads(output) if output.strip() else {}


def require_bucket(bucket):
    require(re.fullmatch(r"kurasecon-releases-[0-9]{12}-apne1", bucket) is not None, "リリース物のバケットの名前が違います")


def download(app, bucket, sha, directory):
    require_bucket(bucket)
    require_sha(sha)
    for filename in (MANIFEST, ARTIFACT):
        key = app.key(sha, filename)
        found = aws("head-object", "--bucket", bucket, "--key", key)
        require(0 < found["ContentLength"] <= LIMITS[filename], f"大きさが正しくありません：{filename}")
        aws("get-object", "--bucket", bucket, "--key", key, "--if-match", found["ETag"], str(Path(directory) / filename))
    return releases.verify(directory, sha)


def publish(app, bucket, sha, directory):
    """manifest を最後に置く。manifest があれば、リリース物もそろっている"""
    require_bucket(bucket)
    manifest = releases.verify(directory, sha)
    for filename in (ARTIFACT, MANIFEST):
        path = Path(directory) / filename
        key = app.key(sha, filename)
        require(0 < path.stat().st_size <= LIMITS[filename], f"大きさが正しくありません：{filename}")
        try:
            aws("put-object", "--bucket", bucket, "--key", key, "--body", str(path), "--if-none-match", "*")
        except subprocess.CalledProcessError:
            # 前の実行が、すでに置いていることがある。同じ中身のときだけ続ける
            with tempfile.TemporaryDirectory() as temporary:
                existing = Path(temporary) / filename
                aws("get-object", "--bucket", bucket, "--key", key, str(existing))
                same = releases.sha256(existing) == releases.sha256(path)
                require(same, f"同じ番号で、中身の違うものがあります：{key}")
    return manifest


def acquire_lock(app, bucket, sha):
    """ほかの実行が切り替えている間は、始めない。結果が分からないまま終わったときは、残しておく"""
    require_bucket(bucket)
    lock = {"id": uuid.uuid4().hex, "sha": sha, "run_id": os.environ.get("GITHUB_RUN_ID", "manual"), "created_at": now()}
    with tempfile.TemporaryDirectory() as temporary:
        path = Path(temporary) / "lock.json"
        path.write_text(json.dumps(lock))
        return aws("put-object", "--bucket", bucket, "--key", app.lock_key, "--body", str(path), "--if-none-match", "*")["ETag"]


def release_lock(app, bucket, etag):
    aws("delete-object", "--bucket", bucket, "--key", app.lock_key, "--if-match", etag)
