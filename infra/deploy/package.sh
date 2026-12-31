#!/bin/bash
# ビルドしたものを、リリース物 1 つにまとめる。使い方：package.sh <SHA> <出力先のフォルダ>
set -euo pipefail
cd "$(dirname "$0")/../.."

sha="$1"
output="$2"
directory="$(mktemp -d)"
trap 'rm -rf -- "$directory"' EXIT
mkdir -p "$output"

cp -R backend/build/distributions/release "$directory/backend"
cp -R frontend/.next/standalone "$directory/frontend"
cp -R frontend/.next/static "$directory/frontend/.next/static"
cp -R frontend/public "$directory/frontend/public"
# 手元の設定が紛れ込まないようにする
rm -f "$directory"/frontend/.env*
mkdir -p "$directory/frontend/scripts"
cp frontend/scripts/demo-staff.mjs "$directory/frontend/scripts/"
echo "KURASECON_RELEASE=$sha" > "$directory/release.env"

tar -czf "$output/release.tar.gz" --owner=0 --group=0 --numeric-owner -C "$directory" .
python3 -B infra/deploy/release.py manifest medi "$sha" "$output" backend/src/main/resources/db/migration
ls -l "$output"
