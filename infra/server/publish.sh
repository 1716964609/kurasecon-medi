#!/bin/bash
# サーバーの準備と、その更新。Mac から実行する。使い方：infra/server/publish.sh
set -euo pipefail
cd "$(dirname "$0")/.."

export AWS_DEFAULT_REGION=ap-northeast-1 AWS_PAGER=""
bucket="kurasecon-releases-$(aws sts get-caller-identity --query Account --output text)-apne1"
instance="$(aws ec2 describe-instances --filters Name=tag:Name,Values=kurasecon-app Name=instance-state-name,Values=running --query 'Reservations[].Instances[].InstanceId' --output text)"
[ -n "$instance" ] || { echo "動いているサーバーがありません" >&2; exit 1; }

directory="$(mktemp -d)"
trap 'rm -rf -- "$directory"' EXIT
COPYFILE_DISABLE=1 tar -czf "$directory/setup.tar.gz" --exclude tests --exclude __pycache__ --exclude .DS_Store server deploy
package="$(shasum -a 256 "$directory/setup.tar.gz" | cut -d ' ' -f 1)"
aws s3api put-object --bucket "$bucket" --key "setup/$package.tar.gz" --body "$directory/setup.tar.gz" > /dev/null

command="$(aws ssm send-command --instance-ids "$instance" --document-name Kurasecon-SetUpServer --parameters "Package=$package" --query Command.CommandId --output text)"
echo "サーバーを準備しています。数分かかります。"
while true; do
  sleep 5
  status="$(aws ssm get-command-invocation --command-id "$command" --instance-id "$instance" --query Status --output text 2> /dev/null || echo Pending)"
  case "$status" in Pending | InProgress | Delayed) ;; *) break ;; esac
done
aws ssm get-command-invocation --command-id "$command" --instance-id "$instance" --query '[StandardOutputContent, StandardErrorContent]' --output text
[ "$status" = Success ]
