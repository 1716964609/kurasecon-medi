resource "aws_s3_bucket" "releases" {
  bucket = "kurasecon-releases-${data.aws_caller_identity.current.account_id}-apne1"

  lifecycle {
    prevent_destroy = true
  }
}

resource "aws_s3_bucket_public_access_block" "releases" {
  bucket = aws_s3_bucket.releases.id

  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_versioning" "releases" {
  bucket = aws_s3_bucket.releases.id

  versioning_configuration {
    status = "Enabled"
  }
}

output "release_bucket" {
  value     = aws_s3_bucket.releases.id
  sensitive = true
}
