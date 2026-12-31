data "aws_iam_openid_connect_provider" "github" {
  url = "https://token.actions.githubusercontent.com"
}

# main から、GitHub の production 環境で動いたときだけ、この権限を借りられる
data "aws_iam_policy_document" "github_assume" {
  statement {
    actions = ["sts:AssumeRoleWithWebIdentity"]

    principals {
      type        = "Federated"
      identifiers = [data.aws_iam_openid_connect_provider.github.arn]
    }

    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:aud"
      values   = ["sts.amazonaws.com"]
    }

    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:sub"
      values   = ["repo:${var.github_repository}:environment:production"]
    }
  }
}

resource "aws_iam_role" "github" {
  name                 = "kurasecon-${local.app}-release"
  assume_role_policy   = data.aws_iam_policy_document.github_assume.json
  max_session_duration = 3600
}

data "aws_iam_policy_document" "github" {
  # 新しいものを置けるが、上書きと削除はできない（NFR-045）
  statement {
    sid       = "PublishNewRelease"
    actions   = ["s3:PutObject"]
    resources = ["${local.release_objects}/releases/*", "${local.release_objects}/lock.json"]

    condition {
      test     = "StringEquals"
      variable = "s3:if-none-match"
      values   = ["*"]
    }
  }

  statement {
    sid       = "ReadRelease"
    actions   = ["s3:GetObject"]
    resources = ["${local.release_objects}/releases/*", "${local.release_objects}/lock.json"]
  }

  # 自分が取ったロックだけを外せる
  statement {
    sid       = "ReleaseLock"
    actions   = ["s3:DeleteObject"]
    resources = ["${local.release_objects}/lock.json"]

    condition {
      test     = "Null"
      variable = "s3:if-match"
      values   = ["false"]
    }

    condition {
      test     = "StringNotEquals"
      variable = "s3:if-match"
      values   = ["*"]
    }
  }

  # 決めた文書だけを、このサーバーに送れる。好きなコマンドは送れない
  statement {
    sid       = "SendDeployment"
    actions   = ["ssm:SendCommand"]
    resources = [aws_ssm_document.deploy.arn, data.aws_instance.app.arn]
  }

  statement {
    sid       = "ReadResult"
    actions   = ["ssm:GetCommandInvocation"]
    resources = ["*"]

    condition {
      test     = "StringEquals"
      variable = "aws:RequestedRegion"
      values   = ["ap-northeast-1"]
    }
  }
}

resource "aws_iam_role_policy" "github" {
  name   = "release"
  role   = aws_iam_role.github.id
  policy = data.aws_iam_policy_document.github.json
}

resource "aws_ssm_document" "deploy" {
  name            = "Kurasecon-Medi-Deploy"
  document_type   = "Command"
  document_format = "JSON"
  target_type     = "/AWS::EC2::Instance"

  content = jsonencode({
    schemaVersion = "2.2"
    description   = "Deploy a published Kurasecon Medi release by commit SHA"

    parameters = {
      ReleaseSha = {
        type              = "String"
        description       = "40-character commit SHA"
        allowedPattern    = "^[0-9a-f]{40}$"
        interpolationType = "ENV_VAR"
      }
    }

    mainSteps = [{
      action = "aws:runShellScript"
      name   = "deploy"

      inputs = {
        timeoutSeconds = "1200"
        runCommand     = ["exec /usr/bin/python3 -B /opt/kurasecon/deploy/deploy.py ${local.app} \"$SSM_ReleaseSha\""]
      }
    }]
  })
}

# 試した人が設定を壊したときに、朝を待たずに元へ戻す
resource "aws_ssm_document" "reset" {
  name            = "Kurasecon-Medi-ResetDemo"
  document_type   = "Command"
  document_format = "JSON"
  target_type     = "/AWS::EC2::Instance"

  content = jsonencode({
    schemaVersion = "2.2"
    description   = "Recreate the fictional demo data of Kurasecon Medi"

    mainSteps = [{
      action = "aws:runShellScript"
      name   = "reset"

      inputs = {
        timeoutSeconds = "900"
        runCommand     = ["exec systemctl start --wait kurasecon-medi-demo-reset.service"]
      }
    }]
  })
}

output "github_secrets" {
  description = "GitHub の production 環境に入れる値。infra/deploy/connect-github.sh が読む"
  sensitive   = true

  value = {
    RELEASE_ROLE   = aws_iam_role.github.arn
    RELEASE_BUCKET = local.release_bucket
    INSTANCE_ID    = data.aws_instance.app.id
  }
}
