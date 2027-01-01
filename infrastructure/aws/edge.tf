variable "origin_header" {
  type      = string
  sensitive = true
  validation {
    condition     = length(var.origin_header) >= 32
    error_message = "Supply a random CloudFront origin header."
  }
}
variable "application_base_url" {
  type        = string
  default     = null
  description = "Application URL used by services. Set to the internal ALB URL for private tests or the CloudFront URL after distribution creation."
  validation {
    condition     = var.application_base_url == null || can(regex("^https?://[^ ]+$", var.application_base_url))
    error_message = "Use an http or https application base URL."
  }
}
resource "aws_lb" "app" {
  name                       = "shortly-demo"
  internal                   = true
  subnets                    = local.private_ids
  security_groups            = [aws_security_group.role["alb"].id]
  drop_invalid_header_fields = true
}
resource "aws_lb_target_group" "app" {
  for_each             = local.services
  name                 = "shortly-${each.key}"
  target_type          = "ip"
  vpc_id               = aws_vpc.demo.id
  port                 = each.value.port
  protocol             = "HTTP"
  deregistration_delay = 30
  health_check {
    path              = "/actuator/health/readiness"
    healthy_threshold = 2
  }
}
resource "aws_lb_listener" "private" {
  load_balancer_arn = aws_lb.app.arn
  port              = 80
  protocol          = "HTTP"
  default_action {
    type = "fixed-response"
    fixed_response {
      content_type = "text/plain"
      status_code  = "403"
    }
  }
}
resource "aws_lb_listener_rule" "app" {
  for_each     = local.services
  listener_arn = aws_lb_listener.private.arn
  priority     = lookup({ analytics = 10, link = 30, redirect = 20 }, each.key)
  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.app[each.key].arn
  }
  condition {
    http_header {
      http_header_name = "X-Shortly-Origin"
      values           = [var.origin_header]
    }
  }
  condition {
    path_pattern { values = lookup({ analytics = ["/api/analytics/*"], link = ["/api/*", "/oauth2/*", "/login/*"], redirect = ["/r/*", "/api/preview/*"] }, each.key) }
  }
}
resource "aws_s3_bucket" "web" { bucket_prefix = "shortly-demo-" }
resource "aws_s3_bucket_public_access_block" "web" {
  bucket                  = aws_s3_bucket.web.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}
resource "aws_cloudfront_origin_access_control" "web" {
  name                              = "shortly-demo"
  origin_access_control_origin_type = "s3"
  signing_behavior                  = "always"
  signing_protocol                  = "sigv4"
}
resource "aws_cloudfront_function" "routes" {
  name    = "shortly-routes"
  runtime = "cloudfront-js-2.0"
  publish = true
  code    = <<-JS
 function handler(event) {
   var r = event.request;
   var p = r.uri;
   if (p === '/' || p.indexOf('/preview/') === 0 || p === '/auth' || p === '/dashboard' || p.indexOf('/dashboard/') === 0) r.uri='/index.html';
   else if (/^\/[A-Za-z0-9]+$/.test(p)) return { statusCode: 302, headers: {location:{value:'/r'+p},'cache-control':{value:'no-store'}} };
   return r;
 }
 JS
}
data "aws_cloudfront_cache_policy" "static" { name = "Managed-CachingOptimized" }
data "aws_cloudfront_cache_policy" "dynamic" { name = "Managed-CachingDisabled" }
data "aws_cloudfront_origin_request_policy" "app" { name = "Managed-AllViewerExceptHostHeader" }
resource "aws_cloudfront_vpc_origin" "app" {
  depends_on = [aws_internet_gateway.demo, aws_lb_listener_rule.app, aws_vpc_security_group_ingress_rule.edge]
  vpc_origin_endpoint_config {
    name                   = "shortly-private"
    arn                    = aws_lb.app.arn
    http_port              = 80
    https_port             = 443
    origin_protocol_policy = "http-only"
    origin_ssl_protocols {
      items    = ["TLSv1.2"]
      quantity = 1
    }
  }
}
resource "aws_cloudfront_distribution" "web" {
  enabled = true
  origin {
    origin_id                = "web"
    domain_name              = aws_s3_bucket.web.bucket_regional_domain_name
    origin_access_control_id = aws_cloudfront_origin_access_control.web.id
  }
  origin {
    origin_id   = "api"
    domain_name = aws_lb.app.dns_name
    custom_header {
      name  = "X-Shortly-Origin"
      value = var.origin_header
    }
    vpc_origin_config {
      vpc_origin_id = aws_cloudfront_vpc_origin.app.id
    }
  }
  default_cache_behavior {
    target_origin_id       = "web"
    allowed_methods        = ["GET", "HEAD"]
    cached_methods         = ["GET", "HEAD"]
    compress               = true
    viewer_protocol_policy = "redirect-to-https"
    cache_policy_id        = data.aws_cloudfront_cache_policy.static.id
    function_association {
      event_type   = "viewer-request"
      function_arn = aws_cloudfront_function.routes.arn
    }
  }
  dynamic "ordered_cache_behavior" {
    for_each = ["/api/*", "/r/*", "/oauth2/*", "/login/*"]
    content {
      path_pattern             = ordered_cache_behavior.value
      target_origin_id         = "api"
      viewer_protocol_policy   = "https-only"
      allowed_methods          = ["GET", "HEAD", "OPTIONS", "POST", "PUT", "PATCH", "DELETE"]
      cached_methods           = ["GET", "HEAD"]
      cache_policy_id          = data.aws_cloudfront_cache_policy.dynamic.id
      origin_request_policy_id = data.aws_cloudfront_origin_request_policy.app.id
    }
  }
  restrictions {
    geo_restriction { restriction_type = "none" }
  }
  viewer_certificate { cloudfront_default_certificate = true }
}
resource "aws_s3_bucket_policy" "web" {
  bucket = aws_s3_bucket.web.id
  policy = jsonencode({ Version = "2012-10-17", Statement = [{ Effect = "Allow", Principal = { Service = "cloudfront.amazonaws.com" }, Action = "s3:GetObject", Resource = "${aws_s3_bucket.web.arn}/*", Condition = { StringEquals = { "AWS:SourceArn" = aws_cloudfront_distribution.web.arn } } }] })
}
output "distribution" { value = aws_cloudfront_distribution.web.domain_name }
output "origin_dns_target" { value = aws_lb.app.dns_name }
