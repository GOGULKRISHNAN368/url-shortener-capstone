locals {
  services = {
    link      = { port = 8081, count = 1, memory = 1024 }
    redirect  = { port = 8082, count = 2, memory = 1024 }
    analytics = { port = 8084, count = 1, memory = 2048 }
  }
  groups = toset(["alb", "link", "redirect", "analytics", "db", "redis", "kafka"])
  flows = merge(
    { for name, app in local.services : "alb-${name}" => { src = "alb", dst = name, port = app.port } },
    { for pair in setproduct(keys(local.services), ["db", "redis", "kafka"]) :
    join("-", pair) => { src = pair[0], dst = pair[1], port = lookup({ db = 5432, redis = 6379, kafka = 9096 }, pair[1]) } }
  )
}
resource "aws_vpc" "demo" {
  cidr_block           = "10.0.0.0/16"
  enable_dns_hostnames = true
  enable_dns_support   = true
  tags                 = { Name = "shortly-demo" }
}
resource "aws_subnet" "zone" {
  count             = 4
  vpc_id            = aws_vpc.demo.id
  cidr_block        = cidrsubnet(aws_vpc.demo.cidr_block, 8, count.index)
  availability_zone = ["ap-south-1a", "ap-south-1b"][count.index % 2]
  tags              = { Name = "shortly-${count.index < 2 ? "public" : "private"}-${count.index % 2}" }
}
locals {
  public_ids  = slice(aws_subnet.zone[*].id, 0, 2)
  private_ids = slice(aws_subnet.zone[*].id, 2, 4)
}
resource "aws_internet_gateway" "demo" { vpc_id = aws_vpc.demo.id }
resource "aws_route_table" "public" {
  vpc_id = aws_vpc.demo.id
  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.demo.id
  }
}
resource "aws_route_table_association" "internet" {
  count          = 2
  subnet_id      = local.public_ids[count.index]
  route_table_id = aws_route_table.public.id
}
resource "aws_security_group" "role" {
  for_each = local.groups
  name     = "shortly-${each.key}"
  vpc_id   = aws_vpc.demo.id
}
resource "aws_vpc_security_group_ingress_rule" "internal" {
  for_each                     = local.flows
  security_group_id            = aws_security_group.role[each.value.dst].id
  referenced_security_group_id = aws_security_group.role[each.value.src].id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
}
resource "aws_vpc_security_group_egress_rule" "internal" {
  for_each                     = local.flows
  security_group_id            = aws_security_group.role[each.value.src].id
  referenced_security_group_id = aws_security_group.role[each.value.dst].id
  ip_protocol                  = "tcp"
  from_port                    = each.value.port
  to_port                      = each.value.port
}
resource "aws_vpc_security_group_egress_rule" "https" {
  for_each          = local.services
  security_group_id = aws_security_group.role[each.key].id
  ip_protocol       = "tcp"
  cidr_ipv4         = "0.0.0.0/0"
  from_port         = 443
  to_port           = 443
}
data "aws_ec2_managed_prefix_list" "cloudfront" { name = "com.amazonaws.global.cloudfront.origin-facing" }
resource "aws_vpc_security_group_ingress_rule" "edge" {
  security_group_id = aws_security_group.role["alb"].id
  prefix_list_id    = data.aws_ec2_managed_prefix_list.cloudfront.id
  ip_protocol       = "tcp"
  from_port         = 80
  to_port           = 80
}
