#!/bin/bash
# 使い方：./init.sh base ／ ./init.sh medi
# state を置くバケットがなければ作り、terraform init まで行う。Mac から実行する
set -euo pipefail
cd "$(dirname "$0")/$1"

region=ap-northeast-1
bucket="kurasecon-tfstate-$(aws sts get-caller-identity --query Account --output text)-apne1"

if ! aws s3api head-bucket --bucket "$bucket" 2> /dev/null; then
  aws s3api create-bucket --bucket "$bucket" --region "$region" --create-bucket-configuration "LocationConstraint=$region" > /dev/null
  aws s3api put-public-access-block --bucket "$bucket" --public-access-block-configuration BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true
  # 壊れたときに、前の state に戻せるようにする
  aws s3api put-bucket-versioning --bucket "$bucket" --versioning-configuration Status=Enabled
fi

terraform init -backend-config="bucket=$bucket"
