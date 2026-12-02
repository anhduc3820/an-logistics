# Tên bucket và vùng truyền lúc init (infra/README.md).
terraform {
  backend "s3" {
    key          = "envs/prod/terraform.tfstate"
    encrypt      = true
    use_lockfile = true
  }
}
