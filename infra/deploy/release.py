"""GitHub Actions の側。リリース物を置き、サーバーに SHA だけを渡し、結果を待つ"""

import json
import os
import re
import subprocess
import sys
import time

import releases
import s3

from app import App, REGION, require, require_sha
from transaction import FAILED_BEFORE_SWITCH, NEEDS_HUMAN, ROLLED_BACK, SUCCEEDED

RESULTS = {
    SUCCEEDED: "成功",
    FAILED_BEFORE_SWITCH: "切り替える前に止めた。前の版のまま動いている",
    ROLLED_BACK: "新しい版が動かず、前の版に戻した",
    NEEDS_HUMAN: "自動では戻せなかった。人が確かめる",
}
POLL_SECONDS = 5
WAIT_SECONDS = 1500


def ssm(operation, *arguments, attempts="3"):
    command = ["aws", "ssm", operation, "--region", REGION, "--output", "json", *arguments]
    environment = {**os.environ, "AWS_PAGER": "", "AWS_MAX_ATTEMPTS": attempts}
    return json.loads(subprocess.run(command, check=True, text=True, stdout=subprocess.PIPE, timeout=60, env=environment).stdout)


def outcome(invocation, sha):
    """終わっていなければ None。成功は、終了コードだけでなく、出力も確かめる"""
    status, code = invocation["Status"], invocation.get("ResponseCode", -1)
    if status in ("Pending", "InProgress", "Delayed", "Cancelling"):
        return None
    lines = invocation.get("StandardOutputContent", "").splitlines()
    if status == "Success" and code == 0:
        finished = any(re.search(rf"(DEPLOYMENT_SUCCEEDED|ALREADY_DEPLOYED) release={sha}$", line) for line in lines)
        return SUCCEEDED if finished else NEEDS_HUMAN
    # 時間切れや取り消しでは、サーバーがどうなったか分からない
    return code if status == "Failed" and code in (FAILED_BEFORE_SWITCH, ROLLED_BACK) else NEEDS_HUMAN


def order(document, instance, sha):
    # 応答だけが失われることがあるので、送る操作は自動でやり直さない
    sent = ssm(
        "send-command", "--instance-ids", instance, "--document-name", document, "--timeout-seconds", "120",
        "--parameters", json.dumps({"ReleaseSha": [sha]}), "--comment", f"release {sha[:12]}", attempts="1",
    )
    command, deadline = sent["Command"]["CommandId"], time.monotonic() + WAIT_SECONDS
    while time.monotonic() < deadline:
        time.sleep(POLL_SECONDS)
        try:
            invocation = ssm("get-command-invocation", "--command-id", command, "--instance-id", instance)
        except subprocess.SubprocessError:
            continue
        result = outcome(invocation, sha)
        if result is not None:
            print(invocation.get("StandardOutputContent", ""), invocation.get("StandardErrorContent", ""), sep="\n")
            return result
    return NEEDS_HUMAN


def deploy(app, sha):
    bucket, instance, document = (os.environ[name] for name in ("RELEASE_BUCKET", "INSTANCE_ID", "DEPLOY_DOCUMENT"))
    require(re.fullmatch(r"i-[0-9a-f]{8,17}", instance) is not None, "サーバーの番号が正しくありません")
    lock = s3.acquire_lock(app, bucket, sha)
    result = order(document, instance, sha)
    # 結果が分からないときは、ロックを残す。人が確かめるまで、次のリリースを始めない
    if result != NEEDS_HUMAN:
        s3.release_lock(app, bucket, lock)
    print(f"結果：{RESULTS[result]}")
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as summary:
            summary.write(f"## {app.name} `{sha[:12]}`\n\n{RESULTS[result]}\n")
    return result


def main(action, name, sha, *rest):
    app = App(name)
    require_sha(sha)
    if action == "manifest":
        directory, migrations = rest
        releases.create_manifest(directory, sha, releases.last_migration(migrations))
    elif action == "publish":
        s3.publish(app, os.environ["RELEASE_BUCKET"], sha, rest[0])
    elif action == "deploy":
        return deploy(app, sha)
    else:
        raise ValueError("使い方：release.py manifest|publish|deploy <名前> <SHA> …")
    return SUCCEEDED


if __name__ == "__main__":
    sys.exit(main(*sys.argv[1:]))
