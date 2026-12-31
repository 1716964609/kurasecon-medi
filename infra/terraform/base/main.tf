# 暮らせこんの共通の土台。ここに置いたソフトは、同じサーバー、データ用のディスク、リリース物の置き場所を使う
terraform {
  required_version = ">= 1.16.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.10"
    }
  }

  # バケットの名前はアカウント番号を含むので、ここには書かず、init.sh が渡す
  backend "s3" {
    key          = "base.tfstate"
    region       = "ap-northeast-1"
    encrypt      = true
    use_lockfile = true
  }
}

# データを国内だけに置く（NFR-020）
provider "aws" {
  region = "ap-northeast-1"

  default_tags {
    tags = { Project = "kurasecon" }
  }
}

data "aws_caller_identity" "current" {}

data "aws_availability_zones" "available" {
  state = "available"
}
