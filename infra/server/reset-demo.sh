#!/bin/bash
# 見本のデータを、すぐに作り直す。Mac から実行する
set -euo pipefail

export AWS_DEFAULT_REGION=ap-northeast-1 AWS_PAGER=""
instance="$(aws ec2 describe-instances --filters Name=tag:Name,Values=kurasecon-app Name=instance-state-name,Values=running --query 'Reservations[].Instances[].InstanceId' --output text)"
command="$(aws ssm send-command --instance-ids "$instance" --document-name Kurasecon-Medi-ResetDemo --query Command.CommandId --output text)"
echo "見本のデータを作り直しています。2 分ほどかかります。"
while true; do
  sleep 5
  status="$(aws ssm get-command-invocation --command-id "$command" --instance-id "$instance" --query Status --output text 2> /dev/null || echo Pending)"
  case "$status" in Pending | InProgress | Delayed) ;; *) break ;; esac
done
echo "結果：$status"
[ "$status" = Success ]
