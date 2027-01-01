# Task definition only. An operator must explicitly run this once against an EMPTY instance.
locals {
  setup_secrets = {
    LINK_PASSWORD      = local.service_secrets["link"]["DB_PASSWORD"]
    READER_PASSWORD    = local.service_secrets["redirect"]["DB_PASSWORD"]
    ANALYTICS_PASSWORD = local.service_secrets["analytics"]["DB_PASSWORD"]
  }
  setup_sql = replace(file("${path.module}/../../scripts/init-db.sql"), "CREATE DATABASE url_shortener", "GRANT link_app, analytics_app, redirect_reader TO shortly_admin;\nCREATE DATABASE url_shortener")
}
resource "aws_iam_role" "bootstrap" {
  provider           = aws.roles
  name               = "shortly-init-execution"
  assume_role_policy = jsonencode({ Version = "2012-10-17", Statement = [{ Effect = "Allow", Action = "sts:AssumeRole", Principal = { Service = "ecs-tasks.amazonaws.com" } }] })
}
resource "aws_iam_role_policy" "bootstrap" {
  provider = aws.roles
  name     = "shortly-init-execution"
  role     = aws_iam_role.bootstrap.id
  policy = jsonencode({ Version = "2012-10-17", Statement = [
    { Effect = "Allow", Action = ["secretsmanager:GetSecretValue"], Resource = concat(values(local.setup_secrets), [aws_db_instance.db.master_user_secret[0].secret_arn]) }
  ] })
}
resource "aws_ecs_task_definition" "bootstrap" {
  family                   = "shortly-db-init"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = 256
  memory                   = 512
  execution_role_arn       = aws_iam_role.bootstrap.arn
  container_definitions = jsonencode([{
    name       = "init"
    image      = "public.ecr.aws/docker/library/postgres:17-alpine"
    essential  = true
    entryPoint = ["sh", "-ec"]
    command = [<<-SCRIPT
    wget -q -O /tmp/rds.pem https://truststore.pki.rds.amazonaws.com/ap-south-1/ap-south-1-bundle.pem
    echo 'ca4a9dc14e06c3f84274eff3ffed0e5d4d3463141593e1159eb4a0904df6cd74  /tmp/rds.pem' | sha256sum -c -
    psql -X -q -w -v ON_ERROR_STOP=1 -d postgres <<'SQL'
    ${local.setup_sql}
    SQL
 SCRIPT
    ]
    secrets = concat([for k, v in local.setup_secrets : { name = k, valueFrom = v }],
    [{ name = "PGPASSWORD", valueFrom = "${aws_db_instance.db.master_user_secret[0].secret_arn}:password::" }])
    environment = [
      { name = "PGUSER", value = "shortly_admin" },
      { name = "PGHOST", value = aws_db_instance.db.address },
      { name = "PGSSLMODE", value = "verify-full" },
      { name = "PGSSLROOTCERT", value = "/tmp/rds.pem" }
    ]
  }])
}
output "init_task_network" {
  value = { subnets = local.public_ids, securityGroups = [aws_security_group.role["link"].id], assignPublicIp = "ENABLED" }
}
output "init_task" { value = aws_ecs_task_definition.bootstrap.arn }
