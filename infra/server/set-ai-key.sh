#!/bin/bash
# 本物の AI（ChatGPT API）の鍵を預け、サーバーに渡す。Mac から実行する。鍵は、画面にも履歴にも残さない
# 使い方：infra/server/set-ai-key.sh。使うのをやめるときは infra/server/set-ai-key.sh --remove
set -euo pipefail

export AWS_DEFAULT_REGION=ap-northeast-1 AWS_PAGER=""
name=/kurasecon/medi/openai-key
if [ "${1:-}" = --remove ]; then
  aws ssm delete-parameter --name "$name"
else
  read -rsp "鍵を貼り付けて、Enter を押してください（画面には出ません）：" key
  echo
  [[ "$key" =~ ^sk-[A-Za-z0-9_-]+$ ]] || { echo "鍵の形が違います。sk- で始まる値を、そのまま貼り付けてください" >&2; exit 1; }
  # 引数で渡すと、プロセスの一覧に鍵が出る。AWS CLI は入力を何度か読み、標準入力では二度目が空になる。
  # そのため、自分だけが読めるファイルで渡し、すぐに消す
  request="$(mktemp)"
  trap 'rm -f -- "$request"' EXIT
  printf '{"Name": "%s", "Type": "SecureString", "Overwrite": true, "Value": "%s"}' "$name" "$key" > "$request"
  aws ssm put-parameter --cli-input-json "file://$request" > /dev/null
  rm -f -- "$request"
  echo "鍵を預けました。続けて、サーバーに渡します。"
fi
exec "$(dirname "$0")/publish.sh"
