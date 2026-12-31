#!/bin/bash
# アプリの記録の終わりのほうを見る。Mac から実行する。使い方：infra/server/logs.sh [行数]
set -euo pipefail

lines="${1:-60}"
[[ "$lines" =~ ^[0-9]{1,4}$ ]] || { echo "行数は数字で指定してください" >&2; exit 1; }

export AWS_DEFAULT_REGION=ap-northeast-1 AWS_PAGER=""
instance="$(aws ec2 describe-instances --filters Name=tag:Name,Values=kurasecon-app Name=instance-state-name,Values=running --query 'Reservations[].Instances[].InstanceId' --output text)"
show() { echo "echo '== $1'; journalctl -u kurasecon-medi-$1.service --no-pager -o cat -n $lines | cut -c 1-400"; }
command="$(aws ssm send-command --instance-ids "$instance" --document-name AWS-RunShellScript \
  --parameters "{\"commands\": [\"$(show api)\", \"$(show web)\", \"$(show demo-reset)\"]}" --query Command.CommandId --output text)"
aws ssm wait command-executed --command-id "$command" --instance-id "$instance"
aws ssm get-command-invocation --command-id "$command" --instance-id "$instance" --query StandardOutputContent --output text
