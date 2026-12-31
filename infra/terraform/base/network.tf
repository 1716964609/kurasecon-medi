# ほかのサービスから切り離した場所に置く。サーバーは IPv4 のグローバルアドレスを持たない
resource "aws_vpc" "main" {
  cidr_block                       = "10.40.0.0/24"
  assign_generated_ipv6_cidr_block = true
  enable_dns_hostnames             = true

  tags = { Name = "kurasecon" }
}

resource "aws_internet_gateway" "main" {
  vpc_id = aws_vpc.main.id

  tags = { Name = "kurasecon" }
}

resource "aws_subnet" "app" {
  vpc_id                          = aws_vpc.main.id
  availability_zone               = data.aws_availability_zones.available.names[var.zone_index]
  cidr_block                      = cidrsubnet(aws_vpc.main.cidr_block, 2, 0)
  ipv6_cidr_block                 = cidrsubnet(aws_vpc.main.ipv6_cidr_block, 8, 0)
  assign_ipv6_address_on_creation = true
  map_public_ip_on_launch         = false

  tags = { Name = "kurasecon-app" }
}

# 外へは IPv6 だけ。IPv4 の経路は作らない
resource "aws_route_table" "app" {
  vpc_id = aws_vpc.main.id

  route {
    ipv6_cidr_block = "::/0"
    gateway_id      = aws_internet_gateway.main.id
  }

  tags = { Name = "kurasecon-app" }
}

resource "aws_route_table_association" "app" {
  subnet_id      = aws_subnet.app.id
  route_table_id = aws_route_table.app.id
}

data "aws_ec2_managed_prefix_list" "cloudfront" {
  name = "com.amazonaws.global.ipv6.cloudfront.origin-facing"
}

resource "aws_security_group" "app" {
  name        = "kurasecon-app"
  description = "Kurasecon application server"
  vpc_id      = aws_vpc.main.id

  tags = { Name = "kurasecon-app" }
}

resource "aws_vpc_security_group_ingress_rule" "https" {
  security_group_id = aws_security_group.app.id
  description       = "HTTPS from CloudFront only"
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443
  prefix_list_id    = data.aws_ec2_managed_prefix_list.cloudfront.id
}

# 証明書の発行元は、確かめに来る場所を公開していない。Nginx は、確認用のファイルのほかは返さない
resource "aws_vpc_security_group_ingress_rule" "certificate" {
  security_group_id = aws_security_group.app.id
  description       = "Let's Encrypt HTTP-01 validation"
  ip_protocol       = "tcp"
  from_port         = 80
  to_port           = 80
  cidr_ipv6         = "::/0"
}

resource "aws_vpc_security_group_egress_rule" "all" {
  security_group_id = aws_security_group.app.id
  description       = "AWS APIs, packages, certificates and telemetry"
  ip_protocol       = "-1"
  cidr_ipv6         = "::/0"
}

# サーバーを作り直しても IPv6 が変わらないように、サーバーとは別に持つ
resource "aws_network_interface" "app" {
  subnet_id          = aws_subnet.app.id
  security_groups    = [aws_security_group.app.id]
  ipv6_address_count = 1

  tags = { Name = "kurasecon-app" }

  lifecycle {
    prevent_destroy = true
  }
}
