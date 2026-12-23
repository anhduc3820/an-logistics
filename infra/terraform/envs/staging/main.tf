provider "aws" {
  region = var.region

  default_tags {
    tags = {
      project = "tms"
      env     = "staging"
    }
  }
}

# Cảnh báo health check của Route 53 (alarms.tf)
provider "aws" {
  alias  = "use1"
  region = "us-east-1"

  default_tags {
    tags = {
      project = "tms"
      env     = "staging"
    }
  }
}

module "env" {
  source = "../../modules/tms-env"

  providers = {
    aws      = aws
    aws.use1 = aws.use1
  }

  env           = "staging"
  region        = var.region
  instance_type = "t4g.small"
  vpc_cidr      = "10.20.0.0/16"

  domain_name       = var.domain_name
  zone_id           = var.zone_id
  bucket_prefix     = var.bucket_prefix
  ecr_registry      = var.ecr_registry
  ecr_app_arn       = var.ecr_app_arn
  ecr_postgres_arn  = var.ecr_postgres_arn
  oidc_provider_arn = var.oidc_provider_arn
  alarm_email       = var.alarm_email

  # Tích hợp ngoài: đổi ở đây rồi apply và triển khai lại (docs/runbooks/deploy.md)
  push_sender        = "none"
  mail_sender        = "none"
  tracking_provider  = "none"
  geocoding_provider = "none"

  # t4g.small chỉ có 2 GB: hạ bộ nhớ so với mức A (tab 1), bootstrap.sh thêm swap. Đo ở lần apply đầu.
  java_xmx          = "512m"
  pg_shared_buffers = "256MB"
  redis_maxmemory   = "64mb"
}
