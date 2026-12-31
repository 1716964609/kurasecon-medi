# データベースとアプリのファイルを置く。サーバーを消しても残り、別のサーバーに付け替えられる（NFR-003）
resource "aws_ebs_volume" "data" {
  availability_zone = aws_subnet.app.availability_zone
  size              = var.data_volume_size
  type              = "gp3"
  encrypted         = true

  tags = {
    Name   = "kurasecon-data"
    Backup = "kurasecon-daily"
  }

  lifecycle {
    prevent_destroy = true
  }
}

resource "aws_volume_attachment" "data" {
  device_name = "/dev/sdf"
  volume_id   = aws_ebs_volume.data.id
  instance_id = aws_instance.app.id

  # 書き込みの途中で外さないように、先にサーバーを止める
  stop_instance_before_detaching = true
}

data "aws_iam_policy_document" "dlm_assume" {
  statement {
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = ["dlm.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "dlm" {
  name               = "kurasecon-dlm"
  assume_role_policy = data.aws_iam_policy_document.dlm_assume.json
}

resource "aws_iam_role_policy_attachment" "dlm" {
  role       = aws_iam_role.dlm.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSDataLifecycleManagerServiceRole"
}

# この仕組みが作ったスナップショットだけを消せるようにする。同じアカウントのほかのものを守る
resource "aws_iam_role_policy" "dlm_guard" {
  name = "delete-only-own-snapshots"
  role = aws_iam_role.dlm.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid      = "DenyDeletingOthers"
      Effect   = "Deny"
      Action   = ["ec2:DeleteSnapshot"]
      Resource = "*"
      Condition = {
        StringNotEquals = { "aws:ResourceTag/Backup" = "kurasecon-daily" }
      }
    }]
  })
}

# 毎朝 5 時に見本のデータを作り直すので、その前の 4 時に取る
resource "aws_dlm_lifecycle_policy" "data" {
  description        = "Kurasecon data volume daily snapshot"
  execution_role_arn = aws_iam_role.dlm.arn
  state              = "ENABLED"

  policy_details {
    resource_types = ["VOLUME"]
    target_tags    = { Backup = "kurasecon-daily" }

    schedule {
      name      = "daily"
      copy_tags = true

      create_rule {
        interval      = 24
        interval_unit = "HOURS"
        times         = ["19:00"] # UTC。日本時間の 4 時
      }

      retain_rule {
        count = 3
      }
    }
  }
}

output "data_volume_id" {
  value = aws_ebs_volume.data.id
}
