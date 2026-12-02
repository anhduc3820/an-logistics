# Thứ dùng chung cho staging và prod: hosted zone, hai kho ECR, nhà cung cấp OIDC của GitHub (ADR-10, tab 8).
# production triển khai đúng ảnh staging đã chạy nên kho ảnh không thuộc riêng môi trường nào.
provider "aws" {
  region = var.region

  default_tags {
    tags = {
      project = "tms"
      env     = "shared"
    }
  }
}
