# Cấu hình KHÔNG bí mật cho render-env.sh. Mật khẩu và khoá (SecureString) do chủ dự án đặt bằng tay,
# nên state Terraform không bao giờ chứa bí mật.
locals {
  config_parameters = {
    domain            = var.domain_name
    region            = var.region
    ecr-registry      = var.ecr_registry
    bucket-proofs     = local.buckets.proofs
    bucket-static     = local.buckets.static
    bucket-backups    = local.buckets.backups
    java-xmx          = var.java_xmx
    pg-shared-buffers = var.pg_shared_buffers
    redis-maxmemory   = var.redis_maxmemory

    # trạng thái của tích hợp ngoài, luôn viết rõ (ENG-504)
    push-sender        = var.push_sender
    mail-sender        = var.mail_sender
    tracking-provider  = var.tracking_provider
    geocoding-provider = var.geocoding_provider
  }
}

resource "aws_ssm_parameter" "config" {
  for_each = local.config_parameters

  name  = "/tms/${var.env}/config/${each.key}"
  type  = "String"
  value = each.value
}

# Mức B đổi tham số này sang địa chỉ RDS mà không sửa mã (tab 8 § Nâng cấp): Terraform chỉ đặt giá trị đầu.
resource "aws_ssm_parameter" "db_url" {
  name  = "/tms/${var.env}/config/db-url"
  type  = "String"
  value = "jdbc:postgresql://db:5432/tms"

  lifecycle {
    ignore_changes = [value]
  }
}
