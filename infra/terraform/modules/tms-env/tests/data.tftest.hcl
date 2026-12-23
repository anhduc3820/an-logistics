# Dữ liệu của một môi trường: ba bucket, snapshot, log, kênh cảnh báo, vai trò khôi phục thử (tab 8, ADR-11).
mock_provider "aws" {}

mock_provider "aws" {
  alias = "use1"
}

override_data {
  target = data.aws_caller_identity.current
  values = { account_id = "123456789012" }
}

override_data {
  target = data.aws_ssm_parameter.al2023_arm64
  values = { insecure_value = "ami-0123456789abcdef0" }
}

variables {
  env               = "staging"
  domain_name       = "staging.tms.example.vn"
  zone_id           = "Z0000000000000"
  instance_type     = "t4g.small"
  vpc_cidr          = "10.20.0.0/16"
  bucket_prefix     = "example-tms"
  ecr_registry      = "123456789012.dkr.ecr.ap-southeast-1.amazonaws.com"
  ecr_app_arn       = "arn:aws:ecr:ap-southeast-1:123456789012:repository/tms-app"
  ecr_postgres_arn  = "arn:aws:ecr:ap-southeast-1:123456789012:repository/tms-postgres"
  oidc_provider_arn = "arn:aws:iam::123456789012:oidc-provider/token.actions.githubusercontent.com"
  alarm_email       = "alerts@example.com"

  push_sender        = "none"
  mail_sender        = "none"
  tracking_provider  = "none"
  geocoding_provider = "none"
}

run "three_buckets" {
  command = plan

  assert {
    condition = (aws_s3_bucket.proofs.bucket == "example-tms-staging-proofs"
      && aws_s3_bucket.static.bucket == "example-tms-staging-static"
    && aws_s3_bucket.backups.bucket == "example-tms-staging-backups")
    error_message = "Ba bucket …-proofs, …-static, …-backups"
  }
  assert {
    condition = alltrue([for rules in [
      aws_s3_bucket_server_side_encryption_configuration.proofs.rule,
      aws_s3_bucket_server_side_encryption_configuration.static.rule,
      aws_s3_bucket_server_side_encryption_configuration.backups.rule,
    ] : one(rules).apply_server_side_encryption_by_default[0].sse_algorithm == "AES256"])
    error_message = "Mã hoá SSE-S3"
  }
}

run "proofs_private_versioned_lifecycle" {
  command = plan

  assert {
    condition = (aws_s3_bucket_public_access_block.proofs.block_public_acls
      && aws_s3_bucket_public_access_block.proofs.block_public_policy
      && aws_s3_bucket_public_access_block.proofs.ignore_public_acls
    && aws_s3_bucket_public_access_block.proofs.restrict_public_buckets)
    error_message = "proofs chặn mọi truy cập công khai"
  }
  assert {
    condition     = aws_s3_bucket_versioning.proofs.versioning_configuration[0].status == "Enabled"
    error_message = "proofs bật versioning"
  }
  assert {
    condition = (anytrue([for r in aws_s3_bucket_lifecycle_configuration.proofs.rule :
      anytrue([for t in r.transition : t.days == 90 && t.storage_class == "STANDARD_IA"])])
      && anytrue([for r in aws_s3_bucket_lifecycle_configuration.proofs.rule :
    anytrue([for v in r.noncurrent_version_expiration : v.noncurrent_days == 30])]))
    error_message = "Standard-IA sau 90 ngày, xoá phiên bản cũ sau 30 ngày"
  }
  assert {
    condition = (toset(one(aws_s3_bucket_cors_configuration.proofs.cors_rule).allowed_methods) == toset(["GET", "PUT"])
    && toset(one(aws_s3_bucket_cors_configuration.proofs.cors_rule).allowed_origins) == toset(["https://staging.tms.example.vn"]))
    error_message = "Trình duyệt PUT ảnh bằng URL ký sẵn từ đúng tên miền (tab 5)"
  }
}

run "static_public_only_basemap" {
  command = plan

  assert {
    condition = (length(jsondecode(aws_s3_bucket_policy.static.policy).Statement) == 1
      && jsondecode(aws_s3_bucket_policy.static.policy).Statement[0].Action == "s3:GetObject"
    && jsondecode(aws_s3_bucket_policy.static.policy).Statement[0].Resource == "arn:aws:s3:::example-tms-staging-static/basemap/*")
    error_message = "Chỉ tiền tố basemap/ đọc công khai"
  }
  assert {
    condition = (toset(one(aws_s3_bucket_cors_configuration.static.cors_rule).allowed_methods) == toset(["GET", "HEAD"])
    && contains(one(aws_s3_bucket_cors_configuration.static.cors_rule).allowed_headers, "Range"))
    error_message = "PMTiles đọc bằng HTTP Range (tab 6)"
  }
}

run "backups_protected" {
  command = plan

  assert {
    condition = (aws_s3_bucket_public_access_block.backups.block_public_policy
      && aws_s3_bucket_public_access_block.backups.restrict_public_buckets
    && aws_s3_bucket_versioning.backups.versioning_configuration[0].status == "Enabled")
    error_message = "backups riêng tư, versioning"
  }
  assert {
    condition = (jsondecode(aws_s3_bucket_policy.backups.policy).Statement[0].Effect == "Deny"
      && contains(jsondecode(aws_s3_bucket_policy.backups.policy).Statement[0].Action, "s3:DeleteObjectVersion")
    && jsondecode(aws_s3_bucket_policy.backups.policy).Statement[0].Condition.StringEquals["aws:PrincipalType"] == "User")
    error_message = "Người dùng IAM không có quyền xoá bản sao lưu"
  }
}

run "daily_snapshot_0100_vietnam" {
  command = plan

  assert {
    condition = (aws_dlm_lifecycle_policy.daily.policy_details[0].schedule[0].create_rule[0].times[0] == "18:00"
      && aws_dlm_lifecycle_policy.daily.policy_details[0].schedule[0].retain_rule[0].count == 14
    && aws_dlm_lifecycle_policy.daily.policy_details[0].target_tags["env"] == "staging")
    error_message = "01:00 giờ Việt Nam (18:00 UTC), giữ 14 bản, theo tag env"
  }
}

run "logs_and_alert_channel" {
  command = plan

  assert {
    condition = (toset(keys(aws_cloudwatch_log_group.container)) == toset(["app", "caddy", "db", "redis"])
      && alltrue([for g in aws_cloudwatch_log_group.container : g.retention_in_days == 30])
    && aws_cloudwatch_log_group.container["app"].name == "/tms/staging/app")
    error_message = "Bốn log group /tms/{env}/… giữ 30 ngày"
  }
  assert {
    condition     = aws_sns_topic_subscription.email.protocol == "email" && aws_sns_topic_subscription.email.endpoint == "alerts@example.com"
    error_message = "Cảnh báo gửi email qua SNS"
  }
}

run "restore_check_role_is_read_only" {
  command = plan

  assert {
    condition = alltrue(flatten([for s in jsondecode(aws_iam_role_policy.restore_check.policy).Statement :
    [for a in flatten([s.Action]) : s.Effect != "Allow" || startswith(a, "s3:Get") || a == "s3:ListBucket" || startswith(a, "ecr:Get") || startswith(a, "ecr:Batch")]]))
    error_message = "Vai trò khôi phục thử chỉ đọc"
  }
  assert {
    condition = anytrue([for s in jsondecode(aws_iam_role_policy.restore_check.policy).Statement :
    s.Effect == "Deny" && contains(flatten([s.Action]), "ssm:GetParameter")])
    error_message = "Máy khôi phục thử không đọc được tham số bí mật"
  }
}

run "instance_cannot_overwrite_releases" {
  command = plan

  assert {
    condition = anytrue([for s in jsondecode(aws_iam_role_policy.instance.policy).Statement :
      s.Effect == "Deny" && contains(flatten([s.Action]), "s3:PutObject") && contains(flatten([s.Action]), "s3:DeleteObject")
    && contains(flatten([try(s.Resource, [])]), "arn:aws:s3:::example-tms-staging-static/releases/*")])
    error_message = "Máy không được ghi đè gói phát hành: prod chạy đúng gói lấy từ bucket staging"
  }
}

run "backups_keep_old_versions_30_days" {
  command = plan

  assert {
    condition = anytrue([for r in aws_s3_bucket_lifecycle_configuration.backups.rule :
    anytrue([for v in r.noncurrent_version_expiration : v.noncurrent_days == 30])])
    error_message = "Phiên bản cũ của kho sao lưu còn 30 ngày"
  }
}
