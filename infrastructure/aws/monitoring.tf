variable "owner_email" {
  type        = string
  default     = null
  description = "Set only after owner approval. Notifications require confirmation."
}
resource "aws_budgets_budget" "demo" {
  count        = var.owner_email == null ? 0 : 1
  name         = "shortly-account-cost"
  budget_type  = "COST"
  limit_amount = "100"
  limit_unit   = "USD"
  time_unit    = "MONTHLY"
  cost_types {
    include_credit = false
    include_refund = false
  }
  dynamic "notification" {
    for_each = [25, 50, 65, 75, 95]
    content {
      comparison_operator        = "GREATER_THAN"
      threshold                  = notification.value
      threshold_type             = "ABSOLUTE_VALUE"
      notification_type          = "ACTUAL"
      subscriber_email_addresses = [var.owner_email]
    }
  }
}
resource "aws_sns_topic" "alerts" {
  name = "shortly-alerts"
  lifecycle { prevent_destroy = true }
}
resource "aws_sns_topic_subscription" "email" {
  count     = var.owner_email == null ? 0 : 1
  topic_arn = aws_sns_topic.alerts.arn
  protocol  = "email"
  endpoint  = var.owner_email
}
resource "aws_cloudwatch_metric_alarm" "targets" {
  for_each            = local.services
  alarm_name          = "shortly-${each.key}-capacity"
  namespace           = "AWS/ApplicationELB"
  metric_name         = "HealthyHostCount"
  comparison_operator = "LessThanThreshold"
  threshold           = each.value.count
  statistic           = "Maximum"
  period              = 60
  evaluation_periods  = 3
  treat_missing_data  = "breaching"
  actions_enabled     = var.activate_services
  alarm_actions       = [aws_sns_topic.alerts.arn]
  dimensions          = { LoadBalancer = aws_lb.app.arn_suffix, TargetGroup = aws_lb_target_group.app[each.key].arn_suffix }
}
resource "aws_ecr_lifecycle_policy" "images" {
  for_each   = local.services
  repository = aws_ecr_repository.app[each.key].name
  policy     = jsonencode({ rules = [{ rulePriority = 1, description = "Keep five images", selection = { tagStatus = "any", countType = "imageCountMoreThan", countNumber = 5 }, action = { type = "expire" } }] })
}
