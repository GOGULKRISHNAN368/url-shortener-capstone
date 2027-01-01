terraform {
  backend "s3" {
    bucket              = "shortly-tfstate-426527705034-ap-south-1"
    key                 = "demo/terraform.tfstate"
    region              = "ap-south-1"
    profile             = "shortly"
    allowed_account_ids = ["426527705034"]
    encrypt             = true
    use_lockfile        = true
  }
}
