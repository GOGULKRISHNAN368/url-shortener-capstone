mock_provider "aws" {}
mock_provider "aws" {
  alias = "roles"
}
run "demo_plan" {
  command = plan
  variables {
    account_id          = "000000000000"
    origin_header       = "mock-only-00000000000000000000000000"
    image_sha           = "0000000000000000000000000000000000000000"
    kafka_bundle_sha256 = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    redis_token         = "mock-only-000000000000000000000"
    activate_services   = true
    application_base_url = "https://demo.example"
  }
  assert {
    condition     = aws_lb.app.internal && !contains(keys(local.service_secrets.analytics), "JWT_PRIVATE_KEY") && length(aws_instance.kafka) == 1 && !aws_instance.kafka[0].associate_public_ip_address && aws_instance.kafka[0].instance_type == "t3.small" && length(aws_ecs_service.app) == 3 && aws_ecs_service.app["redirect"].desired_count == 2 && length(local.private_ids) == 2 && !aws_db_instance.db.publicly_accessible
    error_message = "Unexpected demo topology"
  }
}
