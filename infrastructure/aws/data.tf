resource "aws_db_subnet_group" "db" {
  name       = "shortly"
  subnet_ids = local.private_ids
}
resource "aws_db_instance" "db" {
  identifier                  = "shortly-demo"
  engine                      = "postgres"
  engine_version              = "17.12"
  instance_class              = "db.t4g.micro"
  allocated_storage           = 20
  storage_type                = "gp3"
  storage_encrypted           = true
  publicly_accessible         = false
  username                    = "shortly_admin"
  manage_master_user_password = true
  backup_retention_period     = 1
  final_snapshot_identifier   = "shortly-demo-final"
  db_subnet_group_name        = aws_db_subnet_group.db.name
  vpc_security_group_ids      = [aws_security_group.role["db"].id]
}
resource "aws_elasticache_subnet_group" "cache" {
  name       = "shortly"
  subnet_ids = local.private_ids
}
variable "redis_token" {
  type      = string
  sensitive = true
}
resource "aws_elasticache_replication_group" "cache" {
  replication_group_id       = "shortly-demo"
  description                = "Shortly demo shared cache"
  engine                     = "redis"
  engine_version             = "7.1"
  node_type                  = "cache.t4g.micro"
  num_cache_clusters         = 1
  subnet_group_name          = aws_elasticache_subnet_group.cache.name
  security_group_ids         = [aws_security_group.role["redis"].id]
  at_rest_encryption_enabled = true
  transit_encryption_enabled = true
  auth_token                 = var.redis_token
}
