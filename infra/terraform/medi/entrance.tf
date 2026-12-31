resource "aws_acm_certificate" "entrance" {
  provider = aws.us_east_1

  domain_name       = local.host
  validation_method = "DNS"

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_route53_record" "certificate" {
  for_each = {
    for option in aws_acm_certificate.entrance.domain_validation_options : option.domain_name => option
  }

  zone_id = data.aws_route53_zone.main.zone_id
  name    = each.value.resource_record_name
  type    = each.value.resource_record_type
  records = [each.value.resource_record_value]
  ttl     = 60
}

resource "aws_acm_certificate_validation" "entrance" {
  provider = aws.us_east_1

  certificate_arn         = aws_acm_certificate.entrance.arn
  validation_record_fqdns = [for record in aws_route53_record.certificate : record.fqdn]
}

# CloudFront だけが知る値。Nginx は、これが付いていない接続を断る
resource "random_password" "origin" {
  length  = 48
  special = false
}

resource "aws_ssm_parameter" "origin" {
  name  = "/kurasecon/${local.app}/origin-secret"
  type  = "SecureString"
  value = random_password.origin.result
}

# サーバーの準備（infra/server/bootstrap.sh）が読む
resource "aws_ssm_parameter" "names" {
  for_each = { host = local.host, origin = local.origin }

  name  = "/kurasecon/${local.app}/${each.key}"
  type  = "String"
  value = each.value
}

data "aws_cloudfront_cache_policy" "disabled" {
  name = "Managed-CachingDisabled"
}

data "aws_cloudfront_cache_policy" "optimized" {
  name = "Managed-CachingOptimized"
}

# Host は、サーバーの証明書と同じ名前で届く。見ている人のアドレスは、X-Forwarded-For の最後に付く
data "aws_cloudfront_origin_request_policy" "viewer" {
  name = "Managed-AllViewerExceptHostHeader"
}

resource "aws_cloudfront_response_headers_policy" "entrance" {
  name = "kurasecon-${local.app}"

  security_headers_config {
    content_type_options {
      override = true
    }

    frame_options {
      frame_option = "DENY"
      override     = true
    }

    referrer_policy {
      referrer_policy = "same-origin"
      override        = true
    }

    strict_transport_security {
      access_control_max_age_sec = 31536000
      override                   = true
    }
  }
}

resource "aws_cloudfront_distribution" "entrance" {
  enabled         = true
  is_ipv6_enabled = true
  http_version    = "http2and3"
  aliases         = [local.host]
  comment         = "Kurasecon Medi"

  origin {
    origin_id   = "app"
    domain_name = local.origin

    custom_header {
      name  = "X-Kurasecon-Origin"
      value = random_password.origin.result
    }

    custom_origin_config {
      http_port              = 80
      https_port             = 443
      origin_protocol_policy = "https-only"
      origin_ssl_protocols   = ["TLSv1.2"]
      ip_address_type        = "ipv6"
      origin_read_timeout    = 60
    }
  }

  # 患者の情報を、途中に残さない（NFR-021）
  default_cache_behavior {
    target_origin_id           = "app"
    viewer_protocol_policy     = "redirect-to-https"
    allowed_methods            = ["GET", "HEAD", "OPTIONS", "PUT", "POST", "PATCH", "DELETE"]
    cached_methods             = ["GET", "HEAD"]
    compress                   = true
    cache_policy_id            = data.aws_cloudfront_cache_policy.disabled.id
    origin_request_policy_id   = data.aws_cloudfront_origin_request_policy.viewer.id
    response_headers_policy_id = aws_cloudfront_response_headers_policy.entrance.id
  }

  # 名前に中身のハッシュが入った、画面の部品だけを残す
  ordered_cache_behavior {
    path_pattern               = "/_next/static/*"
    target_origin_id           = "app"
    viewer_protocol_policy     = "redirect-to-https"
    allowed_methods            = ["GET", "HEAD"]
    cached_methods             = ["GET", "HEAD"]
    compress                   = true
    cache_policy_id            = data.aws_cloudfront_cache_policy.optimized.id
    origin_request_policy_id   = data.aws_cloudfront_origin_request_policy.viewer.id
    response_headers_policy_id = aws_cloudfront_response_headers_policy.entrance.id
  }

  # エラーの応答も残さない。初期値では 10 秒残り、入れ替えが終わっても見えないことがある
  dynamic "custom_error_response" {
    for_each = [400, 403, 404, 405, 414, 416, 500, 501, 502, 503, 504]

    content {
      error_code            = custom_error_response.value
      error_caching_min_ttl = 0
    }
  }

  # 国外からのアクセスを断る（NFR-013）
  restrictions {
    geo_restriction {
      restriction_type = "whitelist"
      locations        = ["JP"]
    }
  }

  viewer_certificate {
    acm_certificate_arn      = aws_acm_certificate_validation.entrance.certificate_arn
    ssl_support_method       = "sni-only"
    minimum_protocol_version = "TLSv1.2_2021"
  }

  lifecycle {
    # Free プランに入るときに、コンソールが WAF を付ける
    ignore_changes = [web_acl_id]
  }
}

resource "aws_route53_record" "entrance" {
  for_each = toset(["A", "AAAA"])

  zone_id = data.aws_route53_zone.main.zone_id
  name    = local.host
  type    = each.value

  alias {
    name                   = aws_cloudfront_distribution.entrance.domain_name
    zone_id                = aws_cloudfront_distribution.entrance.hosted_zone_id
    evaluate_target_health = false
  }
}

resource "aws_route53_record" "origin" {
  zone_id = data.aws_route53_zone.main.zone_id
  name    = local.origin
  type    = "AAAA"
  ttl     = 60
  records = data.aws_network_interface.app.ipv6_addresses
}

output "url" {
  value = "https://${local.host}"
}
