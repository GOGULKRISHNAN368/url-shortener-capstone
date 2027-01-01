locals { public_url = coalesce(var.application_base_url, "https://cloudfront-pending.invalid") }
variable "image_sha" {
  type = string
  validation {
    condition     = can(regex("^([a-f0-9]{40}|[a-f0-9]{64})$", var.image_sha))
    error_message = "Use a Git SHA or a SHA256 release identifier."
  }
}
resource "aws_ecs_cluster" "demo" { name = "shortly-cluster" }
resource "aws_ecr_repository" "app" {
  for_each             = local.services
  name                 = "shortly/${each.key}-service"
  image_tag_mutability = "IMMUTABLE"
  image_scanning_configuration { scan_on_push = true }
}
resource "aws_cloudwatch_log_group" "app" {
  for_each          = local.services
  name              = "/shortly/${each.key}"
  retention_in_days = 7
}
resource "aws_iam_role" "execution" {
  provider           = aws.roles
  for_each           = local.services
  name               = "shortly-${each.key}-execution"
  assume_role_policy = jsonencode({ Version = "2012-10-17", Statement = [{ Effect = "Allow", Action = "sts:AssumeRole", Principal = { Service = "ecs-tasks.amazonaws.com" } }] })
}
resource "aws_iam_role_policy" "execution" {
  provider = aws.roles
  for_each = local.services
  name     = "shortly-${each.key}-execution"
  role     = aws_iam_role.execution[each.key].id
  policy = jsonencode({ Version = "2012-10-17", Statement = [
    { Effect = "Allow", Action = ["ecr:GetAuthorizationToken"], Resource = "*" },
    { Effect = "Allow", Action = ["ecr:BatchCheckLayerAvailability", "ecr:GetDownloadUrlForLayer", "ecr:BatchGetImage"], Resource = aws_ecr_repository.app[each.key].arn },
    { Effect = "Allow", Action = ["logs:CreateLogStream", "logs:PutLogEvents"], Resource = "${aws_cloudwatch_log_group.app[each.key].arn}:*" },
    { Effect = "Allow", Action = ["secretsmanager:GetSecretValue"], Resource = values(local.service_secrets[each.key]) }
  ] })
}
resource "aws_ecs_task_definition" "app" {
  for_each                 = local.services
  family                   = "shortly-${each.key}-service"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = 512
  memory                   = each.value.memory
  execution_role_arn       = aws_iam_role.execution[each.key].arn
  container_definitions = jsonencode([{
    name             = each.key, essential = true, image = "${aws_ecr_repository.app[each.key].repository_url}:${var.image_sha}",
    portMappings     = [{ containerPort = each.value.port }],
    healthCheck      = { command = ["CMD-SHELL", "curl -fsS http://localhost:${each.value.port}/actuator/health/liveness || exit 1"], startPeriod = 120, interval = 30, timeout = 5, retries = 3 },
    logConfiguration = { logDriver = "awslogs", options = { "awslogs-region" = "ap-south-1", "awslogs-group" = aws_cloudwatch_log_group.app[each.key].name, "awslogs-stream-prefix" = "app" } },
    secrets          = [for k, v in local.service_secrets[each.key] : { name = k, valueFrom = v }],
    environment = [for k, v in {
      DB_URL                                      = "jdbc:postgresql://${aws_db_instance.db.endpoint}/${each.key == "analytics" ? "shortly_analytics" : "url_shortener"}?sslmode=verify-full&sslrootcert=/etc/ssl/certs/rds.pem"
      DB_USERNAME                                 = lookup({ analytics = "analytics_app", link = "link_app", redirect = "redirect_reader" }, each.key)
      REDIS_HOST                                  = aws_elasticache_replication_group.cache.primary_endpoint_address
      REDIS_SSL                                   = "true"
      KAFKA_BOOTSTRAP_SERVERS                     = "${local.broker_ip}:9096"
      SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL   = "SASL_SSL"
      SPRING_KAFKA_PROPERTIES_SASL_MECHANISM      = "PLAIN"
      SPRING_KAFKA_PROPERTIES_SSL_TRUSTSTORE_TYPE = "PEM"
      ANALYTICS_TOPIC_REPLICATION_FACTOR          = "1"
      BACKEND_BASE_URL                            = local.public_url
      SHORTLY_PUBLIC_BASE_URL                     = local.public_url
      SHORT_URL_BASE_URL                          = "${local.public_url}/r"
      FRONTEND_BASE_URL                           = local.public_url
      FRONTEND_ORIGINS                            = local.public_url
      AUTH_COOKIE_SECURE                          = "true"
      SERVER_SERVLET_SESSION_COOKIE_SECURE        = "true"
    } : { name = k, value = v }]
  }])
}
variable "activate_services" {
  type    = bool
  default = false
}
resource "aws_ecs_service" "app" {
  for_each        = local.services
  name            = "shortly-${each.key}-service"
  cluster         = aws_ecs_cluster.demo.id
  task_definition = aws_ecs_task_definition.app[each.key].arn
  launch_type     = "FARGATE"
  lifecycle {
    precondition {
      condition     = !var.activate_services || (var.kafka_bundle_sha256 != null && alltrue([for name in ["SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG", "SPRING_KAFKA_PROPERTIES_SSL_TRUSTSTORE_CERTIFICATES"] : contains(keys(local.service_secrets[each.key]), name)]))
      error_message = "Stage Kafka and configure each service's SASL login and PEM CA references first."
    }
  }
  desired_count                     = var.activate_services ? each.value.count : 0
  health_check_grace_period_seconds = 150
  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }
  network_configuration {
    assign_public_ip = true
    subnets          = local.public_ids
    security_groups  = [aws_security_group.role[each.key].id]
  }
  load_balancer {
    target_group_arn = aws_lb_target_group.app[each.key].arn
    container_name   = each.key
    container_port   = each.value.port
  }
  depends_on = [aws_lb_listener_rule.app, aws_iam_role_policy.execution, aws_instance.kafka]
}
