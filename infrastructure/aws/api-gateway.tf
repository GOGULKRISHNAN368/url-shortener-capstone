variable "vercel_origin" {
  type        = string
  default     = null
  description = "Final Vercel HTTPS origin. Leave null until the owner authorizes the Vercel deployment."
  validation {
    condition     = var.vercel_origin == null || can(regex("^https://[^ ]+$", var.vercel_origin))
    error_message = "vercel_origin must be an HTTPS origin."
  }
}

resource "aws_security_group" "api_gateway_vpc_link" {
  name        = "shortly-api-gateway-vpc-link"
  description = "Shortly API Gateway VPC Link egress to the internal ALB"
  vpc_id      = aws_vpc.demo.id
  tags        = { Name = "shortly-api-gateway-vpc-link", Project = "Shortly", Environment = "demo", ManagedBy = "Terraform", Purpose = "Capstone" }
}

resource "aws_vpc_security_group_egress_rule" "api_gateway_to_alb" {
  security_group_id            = aws_security_group.api_gateway_vpc_link.id
  referenced_security_group_id = aws_security_group.role["alb"].id
  ip_protocol                  = "tcp"
  from_port                    = 80
  to_port                      = 80
}

resource "aws_vpc_security_group_ingress_rule" "alb_from_api_gateway" {
  security_group_id            = aws_security_group.role["alb"].id
  referenced_security_group_id = aws_security_group.api_gateway_vpc_link.id
  ip_protocol                  = "tcp"
  from_port                    = 80
  to_port                      = 80
}

resource "aws_apigatewayv2_vpc_link" "shortly" {
  name               = "shortly-api-vpc-link"
  security_group_ids = [aws_security_group.api_gateway_vpc_link.id]
  subnet_ids         = local.private_ids
  tags               = { Project = "Shortly", Environment = "demo", ManagedBy = "Terraform", Purpose = "Capstone" }
}

resource "aws_apigatewayv2_api" "shortly" {
  name          = "shortly-public-http"
  protocol_type = "HTTP"
  description   = "Public HTTPS entry point for Shortly through the private ALB"
  dynamic "cors_configuration" {
    for_each = var.vercel_origin == null ? [] : [var.vercel_origin]
    content {
      allow_credentials = true
      allow_headers     = ["content-type", "x-requested-with"]
      allow_methods     = ["GET", "HEAD", "OPTIONS", "POST", "PUT", "PATCH", "DELETE"]
      allow_origins     = [cors_configuration.value]
      expose_headers    = ["location"]
      max_age           = 300
    }
  }
  tags = { Project = "Shortly", Environment = "demo", ManagedBy = "Terraform", Purpose = "Capstone" }
}

resource "aws_apigatewayv2_integration" "shortly" {
  api_id                 = aws_apigatewayv2_api.shortly.id
  integration_type       = "HTTP_PROXY"
  integration_method     = "ANY"
  integration_uri        = aws_lb_listener.private.arn
  connection_type        = "VPC_LINK"
  connection_id          = aws_apigatewayv2_vpc_link.shortly.id
  payload_format_version = "1.0"
  timeout_milliseconds   = 29000
  request_parameters = {
    "overwrite:header.X-Shortly-Origin" = var.origin_header
  }
}

resource "aws_apigatewayv2_route" "shortly" {
  api_id    = aws_apigatewayv2_api.shortly.id
  route_key = "ANY /{proxy+}"
  target    = "integrations/${aws_apigatewayv2_integration.shortly.id}"
}

resource "aws_apigatewayv2_route" "root" {
  api_id    = aws_apigatewayv2_api.shortly.id
  route_key = "ANY /"
  target    = "integrations/${aws_apigatewayv2_integration.shortly.id}"
}

resource "aws_apigatewayv2_stage" "default" {
  api_id      = aws_apigatewayv2_api.shortly.id
  name        = "$default"
  auto_deploy = true
  tags        = { Project = "Shortly", Environment = "demo", ManagedBy = "Terraform", Purpose = "Capstone" }
}

output "api_gateway_endpoint" { value = aws_apigatewayv2_api.shortly.api_endpoint }
output "api_gateway_id" { value = aws_apigatewayv2_api.shortly.id }
output "api_gateway_vpc_link_id" { value = aws_apigatewayv2_vpc_link.shortly.id }
