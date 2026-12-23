provider "aws" {
  region = var.region

  default_tags {
    tags = {
      project = "tms"
      env     = "prod"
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
      env     = "prod"
    }
  }
}

module "env" {
  source = "../../modules/tms-env"

  providers = {
    aws      = aws
    aws.use1 = aws.use1
  }

  env           = "prod"
  region        = var.region
  instance_type = "t4g.medium"
  vpc_cidr      = "10.10.0.0/16"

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

  staging_static_bucket = var.staging_static_bucket
}
