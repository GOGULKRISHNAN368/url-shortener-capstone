locals {
  broker_ip = cidrhost(aws_subnet.zone[2].cidr_block, 10)
}
variable "kafka_bundle_sha256" {
  type    = string
  default = null
  validation {
    condition     = var.kafka_bundle_sha256 == null || can(regex("^[a-f0-9]{64}$", var.kafka_bundle_sha256))
    error_message = "Provide the SHA256 of the reviewed private broker bundle."
  }
}
data "aws_ami" "linux" {
  filter {
    name   = "image-id"
    values = ["ami-0c471f8bbadcf708b"]
  }
  owners      = ["amazon"]
  most_recent = true
  filter {
    name   = "name"
    values = ["al2023-ami-2023.*-kernel-6.1-x86_64"]
  }
  filter {
    name   = "free-tier-eligible"
    values = ["true"]
  }
}
resource "aws_s3_bucket" "broker" { bucket_prefix = "shortly-broker-" }
resource "aws_s3_bucket_public_access_block" "broker" {
  bucket                  = aws_s3_bucket.broker.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}
resource "aws_iam_role" "broker" {
  provider           = aws.roles
  name               = "shortly-kafka"
  assume_role_policy = jsonencode({ Version = "2012-10-17", Statement = [{ Effect = "Allow", Principal = { Service = "ec2.amazonaws.com" }, Action = "sts:AssumeRole" }] })
}
resource "aws_iam_instance_profile" "broker" {
  provider = aws.roles
  name     = "shortly-kafka"
  role     = aws_iam_role.broker.name
}
resource "aws_iam_role_policy" "broker" {
  provider = aws.roles
  name     = "shortly-bundle-read"
  role     = aws_iam_role.broker.id
  policy   = jsonencode({ Version = "2012-10-17", Statement = [{ Effect = "Allow", Action = "s3:GetObject", Resource = "${aws_s3_bucket.broker.arn}/broker.tgz", Condition = { StringEquals = { "aws:SourceVpce" = aws_vpc_endpoint.s3.id } } }] })
}
resource "aws_vpc_endpoint" "s3" {
  vpc_id          = aws_vpc.demo.id
  service_name    = "com.amazonaws.ap-south-1.s3"
  route_table_ids = [aws_vpc.demo.main_route_table_id]
  policy          = jsonencode({ Version = "2012-10-17", Statement = [{ Effect = "Allow", Principal = "*", Action = "s3:GetObject", Resource = "${aws_s3_bucket.broker.arn}/broker.tgz" }] })
}
resource "aws_vpc_security_group_egress_rule" "bundle" {
  security_group_id = aws_security_group.role["kafka"].id
  prefix_list_id    = aws_vpc_endpoint.s3.prefix_list_id
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443
}
resource "aws_instance" "kafka" {
  count                       = var.kafka_bundle_sha256 == null ? 0 : 1
  ami                         = data.aws_ami.linux.id
  instance_type               = "t3.small"
  subnet_id                   = local.private_ids[0]
  private_ip                  = local.broker_ip
  associate_public_ip_address = false
  vpc_security_group_ids      = [aws_security_group.role["kafka"].id]
  iam_instance_profile        = aws_iam_instance_profile.broker.name
  metadata_options {
    http_tokens                 = "required"
    http_put_response_hop_limit = 1
  }
  credit_specification { cpu_credits = "standard" }
  root_block_device {
    encrypted   = true
    volume_type = "gp3"
    volume_size = 30
  }
  tags                        = { Name = "shortly-kafka" }
  volume_tags                 = { Project = "Shortly", Environment = "demo", ManagedBy = "Terraform", Purpose = "Capstone" }
  user_data                   = templatefile("${path.module}/broker.sh.tftpl", { bucket = aws_s3_bucket.broker.id, sha = var.kafka_bundle_sha256, ip = local.broker_ip })
  user_data_replace_on_change = true
  depends_on                  = [aws_iam_role_policy.broker, aws_vpc_security_group_egress_rule.bundle, aws_s3_bucket_public_access_block.broker]
}
output "broker_bucket" { value = aws_s3_bucket.broker.id }
