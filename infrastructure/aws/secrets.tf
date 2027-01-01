locals {
  shared   = ["REDIS_PASSWORD", "SPRING_KAFKA_PROPERTIES_SSL_TRUSTSTORE_CERTIFICATES"]
  verified = ["JWT_PUBLIC_KEY"]
  private_keys = {
    link      = ["GOOGLE_CLIENT_ID", "GOOGLE_CLIENT_SECRET", "SAFE_BROWSING_API_KEY", "JWT_PRIVATE_KEY"]
    redirect  = ["ANALYTICS_VISITOR_HMAC_SECRET"]
    analytics = []
  }
  secret_names = { for service, names in local.private_keys : service => merge(
    { for key in concat(local.shared, service == "redirect" ? [] : local.verified) : key => "shared/${key}" },
    { for key in concat(names, ["DB_PASSWORD", "SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG"]) : key => "${service}/${key}" }
  ) }
  service_secrets = { for svc, refs in local.secret_names : svc => { for key, path in refs : key => aws_secretsmanager_secret.app[path].arn } }
}

# Values are delivered separately. Only metadata belongs to this resource.
resource "aws_secretsmanager_secret" "app" {
  for_each = toset(flatten([for refs in values(local.secret_names) : values(refs)]))
  name     = "shortly/demo/${each.key}"
}
output "secret_names" { value = keys(aws_secretsmanager_secret.app) }
