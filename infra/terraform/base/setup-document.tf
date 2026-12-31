# Mac から infra/server/publish.sh が呼ぶ。サーバーの準備と、その更新を、同じ手順で行う
resource "aws_ssm_document" "setup" {
  name            = "Kurasecon-SetUpServer"
  document_type   = "Command"
  document_format = "JSON"
  target_type     = "/AWS::EC2::Instance"

  content = jsonencode({
    schemaVersion = "2.2"
    description   = "Install or update the Kurasecon server from a verified package"

    parameters = {
      Package = {
        type              = "String"
        description       = "SHA-256 of the setup package"
        allowedPattern    = "^[0-9a-f]{64}$"
        interpolationType = "ENV_VAR"
      }
    }

    mainSteps = [{
      action = "aws:runShellScript"
      name   = "setUpServer"

      inputs = {
        timeoutSeconds = "1800"

        runCommand = [
          "set -euo pipefail",
          "umask 077",
          "directory=\"$(mktemp -d)\"",
          "trap 'rm -rf -- \"$directory\"' EXIT",
          "aws s3api get-object --region ap-northeast-1 --endpoint-url https://s3.dualstack.ap-northeast-1.amazonaws.com --bucket ${aws_s3_bucket.releases.id} --key \"setup/$SSM_Package.tar.gz\" \"$directory/setup.tar.gz\" > /dev/null",
          "echo \"$SSM_Package  $directory/setup.tar.gz\" | sha256sum --check --quiet",
          "tar -xzf \"$directory/setup.tar.gz\" -C \"$directory\" --no-same-owner",
          "KURASECON_BUCKET=${aws_s3_bucket.releases.id} KURASECON_DATA_VOLUME=${aws_ebs_volume.data.id} /bin/bash \"$directory/server/bootstrap.sh\"",
        ]
      }
    }]
  })
}
