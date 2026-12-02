# State trên S3 với khoá bằng file (không cần DynamoDB). Tên bucket và vùng truyền lúc init, không ghi trong repo:
#   terraform init -backend-config="bucket=<bucket state>" -backend-config="region=ap-southeast-1"
terraform {
  backend "s3" {
    key          = "global/terraform.tfstate"
    encrypt      = true
    use_lockfile = true
  }
}
