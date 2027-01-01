terraform {
  required_version = ">= 1.10"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "= 5.100.0"
    }
  }
}
variable "role_profile" {
  type    = string
  default = null
  validation {
    condition     = var.role_profile == null || contains(["shortly", "shortly-owner"], var.role_profile)
    error_message = "Select shortly, shortly-owner, or use the ambient CloudShell credentials."
  }
}
provider "aws" {
  alias               = "roles"
  region              = "ap-south-1"
  profile             = var.role_profile
  allowed_account_ids = [var.account_id]
  default_tags {
    tags = { Project = "Shortly", Environment = "demo", ManagedBy = "Terraform", Purpose = "Capstone" }
  }
}
provider "aws" {
  region              = "ap-south-1"
  profile             = var.role_profile
  allowed_account_ids = [var.account_id]
  default_tags {
    tags = { Project = "Shortly", Environment = "demo", ManagedBy = "Terraform", Purpose = "Capstone" }
  }
}
variable "account_id" {
  type = string
  validation {
    condition     = can(regex("^[0-9]{12}$", var.account_id))
    error_message = "Supply the approved demo account ID."
  }
}
