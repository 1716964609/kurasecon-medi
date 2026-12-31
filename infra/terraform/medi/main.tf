# 暮らせこん・メディだけのもの。サーバーとデータ用のディスクは、base にある
terraform {
  required_version = ">= 1.16.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.10"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.7"
    }
  }

  # バケットの名前はアカウント番号を含むので、ここには書かず、init.sh が渡す
  backend "s3" {
    key          = "medi.tfstate"
    region       = "ap-northeast-1"
    encrypt      = true
    use_lockfile = true
  }
}

provider "aws" {
  region = "ap-northeast-1"

  default_tags {
    tags = { Project = "kurasecon", App = "medi" }
  }
}

# CloudFront の証明書は、この場所にしか置けない。患者のデータは置かない
provider "aws" {
  alias  = "us_east_1"
  region = "us-east-1"

  default_tags {
    tags = { Project = "kurasecon", App = "medi" }
  }
}

locals {
  app             = "medi"
  host            = "kurasecon-medi.${var.domain}"
  origin          = "origin-kurasecon.${var.domain}"
  release_bucket  = "kurasecon-releases-${data.aws_caller_identity.current.account_id}-apne1"
  release_objects = "arn:aws:s3:::${local.release_bucket}/${local.app}"
}

data "aws_caller_identity" "current" {}

data "aws_instance" "app" {
  filter {
    name   = "tag:Name"
    values = ["kurasecon-app"]
  }

  filter {
    name   = "instance-state-name"
    values = ["pending", "running", "stopping", "stopped"]
  }
}

data "aws_network_interface" "app" {
  filter {
    name   = "tag:Name"
    values = ["kurasecon-app"]
  }
}

# ゾーンは別のサービスが作り、管理している。ここでは行を足すだけにする
data "aws_route53_zone" "main" {
  name = var.domain
}
