"""版の切り替えと、失敗したときの自動ロールバック"""

import sys

import releases
import state

SUCCEEDED, FAILED_BEFORE_SWITCH, ROLLED_BACK, NEEDS_HUMAN = 0, 10, 20, 22


def log(event, **values):
    print(" ".join([state.now(), event, *(f"{key}={value}" for key, value in values.items())]), flush=True)


def attempt(step, *arguments):
    """サーバーへの操作が失敗しても、止まらずにロールバックへ進む"""
    try:
        return step(*arguments) is not False
    except Exception as error:  # 何が起きても、前の版に戻すことを優先する
        log("STEP_FAILED", step=getattr(step, "__name__", "?"), error=type(error).__name__)
        return False


def bring_back(app, server, current):
    """前の版と、必要なら前のデータベースに戻す。起動はしない"""
    server.stop()
    # 新しい版のマイグレーションが進んでいたら、切り替える前の中身に戻す
    if current["schema_before"] is not None and server.schema_version() != current["schema_before"]:
        server.restore()
        log("DATABASE_RESTORED", schema_version=current["schema_before"])
    if current["previous"] is None:
        releases.forget(app)
    else:
        releases.switch(app, current["previous"])


def finish_rollback(app, server, current, reason):
    previous = current["previous"]
    if previous is not None and not (attempt(server.start) and attempt(server.wait_ready, previous)):
        state.move(app.state, "ROLLBACK_FAILED", reason)
        log("ROLLBACK_FAILED", previous=previous)
        return NEEDS_HUMAN
    state.move(app.state, "ROLLED_BACK", reason)
    # 最初の版が動かなかったときは、見せるものがないので、入口は閉めたままにする
    if previous is not None:
        server.open()
    log("ROLLBACK_SUCCEEDED", previous=previous)
    return ROLLED_BACK


def roll_back(app, server, reason):
    log("ROLLBACK_STARTED", reason=reason)
    current = state.move(app.state, "ROLLING_BACK", reason)
    if not attempt(bring_back, app, server, current):
        state.move(app.state, "ROLLBACK_FAILED", reason)
        log("ROLLBACK_FAILED", previous=current["previous"])
        return NEEDS_HUMAN
    return finish_rollback(app, server, current, reason)


def deploy(app, server, target):
    unfinished = state.read(app.state)
    if unfinished is not None and unfinished["phase"] not in state.FINISHED:
        log("UNFINISHED_TRANSACTION", phase=unfinished["phase"])
        return NEEDS_HUMAN
    previous = releases.current(app)
    if previous == target and attempt(server.wait_ready, target):
        log("ALREADY_DEPLOYED", release=target)
        return SUCCEEDED
    if previous == target:
        log("CURRENT_RELEASE_UNHEALTHY", release=target)
        return FAILED_BEFORE_SWITCH
    manifest = releases.check_release(app, target)
    state.begin(app.state, previous, target)

    def prepare():
        server.close()
        server.stop()
        version = server.schema_version()
        # 前の版に手で戻すときは、データベースのほうが新しい。足すだけの決まりなので、そのまま動く
        server.back_up()
        return version

    try:
        schema_before = prepare()
    except Exception as error:
        log("PREPARATION_FAILED", error=type(error).__name__)
        state.move(app.state, "FAILED_BEFORE_SWITCH", "preparation_failed")
        if previous is not None and attempt(server.start) and attempt(server.wait_ready, previous):
            server.open()
            return FAILED_BEFORE_SWITCH
        return NEEDS_HUMAN if previous is not None else FAILED_BEFORE_SWITCH

    # 向け先を変える前に、何をしようとしているかを残す
    state.move(app.state, "SWITCHING", schema_before=schema_before)
    if not attempt(releases.switch, app, target):
        return roll_back(app, server, "switch_failed")
    state.move(app.state, "VALIDATING")
    if not attempt(server.start):
        return roll_back(app, server, "start_failed")
    if not attempt(server.wait_ready, target):
        return roll_back(app, server, "not_ready")
    if not attempt(lambda: server.schema_version() >= manifest["schema_version"]):
        return roll_back(app, server, "migration_missing")
    state.move(app.state, "SUCCEEDED")
    server.open()
    attempt(releases.remove_old, app, {target, previous})
    log("DEPLOYMENT_SUCCEEDED", release=target)
    return SUCCEEDED


def recover_before_start(app, server):
    """サーバーが起動したとき、アプリより先に動く。切り替えの途中で落ちていたら、前の版に戻しておく"""
    current = state.read(app.state)
    if current is None or current["phase"] in state.FINISHED:
        return SUCCEEDED
    if current["phase"] == "PREPARING":
        state.move(app.state, "FAILED_BEFORE_SWITCH", "interrupted")
        return SUCCEEDED
    server.close()
    if current["phase"] != "ROLLING_BACK":
        current = state.move(app.state, "ROLLING_BACK", "interrupted")
    if not attempt(bring_back, app, server, current):
        state.move(app.state, "ROLLBACK_FAILED", "interrupted")
        return NEEDS_HUMAN
    return SUCCEEDED


def recover_after_start(app, server):
    """アプリが起動した後に動く。戻した版が動いていることを確かめて、入口を開ける"""
    current = state.read(app.state)
    if current is None or current["phase"] in state.FINISHED:
        return SUCCEEDED
    if current["phase"] != "ROLLING_BACK":
        return NEEDS_HUMAN
    return SUCCEEDED if finish_rollback(app, server, current, "interrupted") == ROLLED_BACK else NEEDS_HUMAN


if __name__ == "__main__":
    from app import App
    from server import Server

    action, name = sys.argv[1], sys.argv[2]
    application = App(name)
    held = state.lock(application.state)
    sys.exit({"before-start": recover_before_start, "after-start": recover_after_start}[action](application, Server(application)))
