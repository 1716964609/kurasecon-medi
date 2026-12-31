#!/bin/bash
# GitHub の production 環境を作り、リリースに要る値を入れる。Mac から、medi の apply の後に 1 回だけ実行する
set -euo pipefail
cd "$(dirname "$0")/../.."

repository="$(gh repo view --json nameWithOwner --jq .nameWithOwner)"

# main からだけリリースできるようにする
gh api --silent --method PUT "repos/$repository/environments/production" --input - << 'SETTINGS'
{ "deployment_branch_policy": { "protected_branches": false, "custom_branch_policies": true } }
SETTINGS
gh api "repos/$repository/environments/production/deployment-branch-policies" --jq '.branch_policies[].name' | grep -x main > /dev/null \
  || gh api --silent --method POST "repos/$repository/environments/production/deployment-branch-policies" -f name=main

terraform -chdir=infra/terraform/medi output -json github_secrets | python3 -c '
import json, subprocess, sys
for name, value in json.load(sys.stdin).items():
    subprocess.run(["gh", "secret", "set", name, "--env", "production"], input=value, text=True, check=True)
'
gh variable set RELEASE_ENABLED --body true
echo "つなぎました：$repository"
