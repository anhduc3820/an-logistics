# Cảnh báo (tab 8 § Giám sát và cảnh báo): ngưỡng, mức, nguồn số đo và kênh SNS.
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

override_resource {
  target          = aws_sns_topic.alerts
  override_during = plan
  values          = { arn = "arn:aws:sns:ap-southeast-1:123456789012:tms-alerts" }
}

override_resource {
  target          = aws_instance.app
  override_during = plan
  values          = { id = "i-0123456789abcdef0" }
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

run "server_alarms" {
  command = plan

  assert {
    condition = (aws_cloudwatch_metric_alarm.disk.alarm_name == "tms-staging-sev2-disk"
      && aws_cloudwatch_metric_alarm.disk.namespace == "CWAgent"
      && aws_cloudwatch_metric_alarm.disk.metric_name == "disk_used_percent"
      && aws_cloudwatch_metric_alarm.disk.dimensions == tomap({ InstanceId = "i-0123456789abcdef0", path = "/" })
      && aws_cloudwatch_metric_alarm.disk.comparison_operator == "GreaterThanThreshold"
    && aws_cloudwatch_metric_alarm.disk.threshold == 80)
    error_message = "Đĩa > 80%, đúng số đo của CloudWatch agent"
  }
  assert {
    condition = (aws_cloudwatch_metric_alarm.memory.metric_name == "mem_used_percent"
      && aws_cloudwatch_metric_alarm.memory.dimensions == tomap({ InstanceId = "i-0123456789abcdef0" })
      && aws_cloudwatch_metric_alarm.memory.threshold == 90
    && aws_cloudwatch_metric_alarm.memory.period * aws_cloudwatch_metric_alarm.memory.evaluation_periods == 600)
    error_message = "Bộ nhớ > 90% trong 10 phút"
  }
  assert {
    condition = alltrue([for alarm in [aws_cloudwatch_metric_alarm.disk, aws_cloudwatch_metric_alarm.memory,
      aws_cloudwatch_metric_alarm.events_failed, aws_cloudwatch_metric_alarm.redis, aws_cloudwatch_metric_alarm.http_5xx] :
      alarm.alarm_actions == toset(["arn:aws:sns:ap-southeast-1:123456789012:tms-alerts"])
    && alarm.ok_actions == toset(["arn:aws:sns:ap-southeast-1:123456789012:tms-alerts"])])
    error_message = "Mọi cảnh báo báo và báo hết qua SNS"
  }
  # số đo máy thiếu thì để nguyên; số đo của ứng dụng và tỷ lệ lỗi thiếu thì không báo (máy chết do health check lo)
  assert {
    condition = (aws_cloudwatch_metric_alarm.disk.treat_missing_data == "missing"
      && aws_cloudwatch_metric_alarm.memory.treat_missing_data == "missing"
      && aws_cloudwatch_metric_alarm.events_failed.treat_missing_data == "notBreaching"
      && aws_cloudwatch_metric_alarm.redis.treat_missing_data == "notBreaching"
    && aws_cloudwatch_metric_alarm.http_5xx.treat_missing_data == "notBreaching")
    error_message = "Cách xử lý số đo thiếu của từng cảnh báo"
  }
}

run "backup_failure_alarm" {
  command = plan

  # cả staging: số đo chỉ có khi sao lưu thất bại, máy tắt ban đêm không gây báo giả
  assert {
    condition = (aws_cloudwatch_metric_alarm.backup_failed.alarm_name == "tms-staging-sev2-backup-failed"
      && aws_cloudwatch_metric_alarm.backup_failed.namespace == "TMS/Backup"
      && aws_cloudwatch_metric_alarm.backup_failed.metric_name == "BackupFailed"
      && aws_cloudwatch_metric_alarm.backup_failed.dimensions == tomap({ Env = "staging" })
      && aws_cloudwatch_metric_alarm.backup_failed.statistic == "Maximum"
      && aws_cloudwatch_metric_alarm.backup_failed.comparison_operator == "GreaterThanOrEqualToThreshold"
      && aws_cloudwatch_metric_alarm.backup_failed.threshold == 1
      && aws_cloudwatch_metric_alarm.backup_failed.treat_missing_data == "notBreaching"
    && aws_cloudwatch_metric_alarm.backup_failed.alarm_actions == toset(["arn:aws:sns:ap-southeast-1:123456789012:tms-alerts"]))
    error_message = "Sao lưu full hoặc diff thất bại thì báo qua SNS"
  }
  # không có thư "hết báo": hết số đo không có nghĩa là đã sao lưu được
  assert {
    condition     = try(length(aws_cloudwatch_metric_alarm.backup_failed.ok_actions), 0) == 0
    error_message = "Cảnh báo sao lưu không gửi thư báo hết"
  }
}

run "application_alarms" {
  command = plan

  # tên số đo và chiều do CloudWatchMetricsConfigTest cố định
  assert {
    condition = (aws_cloudwatch_metric_alarm.events_failed.namespace == "TMS/App"
      && aws_cloudwatch_metric_alarm.events_failed.metric_name == "tms.events.failed.value"
      && aws_cloudwatch_metric_alarm.events_failed.dimensions == tomap({ env = "staging" })
      && aws_cloudwatch_metric_alarm.events_failed.comparison_operator == "GreaterThanThreshold"
    && aws_cloudwatch_metric_alarm.events_failed.threshold == 0)
    error_message = "Có bản ghi sự kiện FAILED quá 10 phút"
  }
  # TC-111-C2: tên kiểm tra khớp ConsistencyCheck.tag()
  assert {
    condition = (toset(keys(aws_cloudwatch_metric_alarm.consistency)) == toset(["pending_tasks", "cancelled_orders", "lost_orders", "trip_km", "shared_resources"])
      && alltrue([for check, alarm in aws_cloudwatch_metric_alarm.consistency :
        alarm.metric_name == "tms.consistency.violations.value"
        && alarm.namespace == "TMS/App"
        && alarm.dimensions == tomap({ env = "staging", check = check })
        && alarm.comparison_operator == "GreaterThanThreshold"
        && alarm.threshold == 0
        && alarm.alarm_actions == toset(["arn:aws:sns:ap-southeast-1:123456789012:tms-alerts"])
    && alarm.treat_missing_data == "notBreaching"]))
    error_message = "Mỗi kiểm tra nhất quán một cảnh báo khi có vi phạm"
  }
  assert {
    condition     = length(aws_cloudwatch_metric_alarm.consistency_stale) == 0
    error_message = "staging tắt ban đêm nên không báo việc kiểm tra nhất quán không chạy"
  }
  assert {
    condition = (aws_cloudwatch_metric_alarm.redis.metric_name == "tms.redis.unavailable.value"
      && aws_cloudwatch_metric_alarm.redis.dimensions == tomap({ env = "staging" })
      && aws_cloudwatch_metric_alarm.redis.statistic == "Minimum"
      && aws_cloudwatch_metric_alarm.redis.threshold == 1
    && aws_cloudwatch_metric_alarm.redis.period * aws_cloudwatch_metric_alarm.redis.evaluation_periods == 300)
    error_message = "Redis không kết nối được quá 5 phút"
  }
}

run "http_5xx_rate_from_caddy_log" {
  command = plan

  assert {
    condition = alltrue([for filter in [aws_cloudwatch_log_metric_filter.requests, aws_cloudwatch_log_metric_filter.errors] :
      filter.log_group_name == "/tms/staging/caddy"
      && strcontains(filter.pattern, "$.logger = \"http.log.access*\"")
      && strcontains(filter.pattern, "$.request.uri != \"/actuator/health\"")
    && one(filter.metric_transformation).namespace == "TMS/Http/staging"])
    error_message = "Đếm từ log truy cập của Caddy, bỏ health check, tách theo môi trường"
  }
  assert {
    condition     = strcontains(aws_cloudwatch_log_metric_filter.errors.pattern, "$.status >= 500")
    error_message = "Chỉ đếm 5xx"
  }
  assert {
    condition = (aws_cloudwatch_metric_alarm.http_5xx.threshold == 2
      && anytrue([for q in aws_cloudwatch_metric_alarm.http_5xx.metric_query :
    q.return_data == true && q.expression == "IF(total > 0, 100 * FILL(errors, 0) / total, 0)"]))
    error_message = "Tỷ lệ 5xx > 2%, không chia cho 0"
  }
  assert {
    condition = alltrue([for q in aws_cloudwatch_metric_alarm.http_5xx.metric_query :
    length(q.metric) == 0 || one(q.metric).period == 300])
    error_message = "Cửa sổ 5 phút"
  }
}

run "staging_has_no_night_alarms" {
  command = plan

  # staging tắt ban đêm: health check và tuổi WAL sẽ báo giả
  assert {
    condition = (length(aws_cloudwatch_metric_alarm.health) == 0 && length(aws_cloudwatch_metric_alarm.wal_archive) == 0
    && length(aws_cloudwatch_metric_alarm.cleanup_stale) == 0 && length(aws_sns_topic.alerts_use1) == 0)
    error_message = "staging không có cảnh báo health check và WAL"
  }
}

run "prod_health_and_wal" {
  command = plan

  variables {
    env                   = "prod"
    domain_name           = "tms.example.vn"
    instance_type         = "t4g.medium"
    staging_static_bucket = "example-tms-staging-static"
  }

  override_resource {
    target          = aws_sns_topic.alerts_use1
    override_during = plan
    values          = { arn = "arn:aws:sns:us-east-1:123456789012:tms-alerts" }
  }

  override_resource {
    target          = aws_route53_health_check.app
    override_during = plan
    values          = { id = "11111111-2222-3333-4444-555555555555" }
  }

  # số đo của health check Route 53 chỉ có ở us-east-1, kênh SNS cũng phải ở đó
  assert {
    condition = (aws_cloudwatch_metric_alarm.health[0].alarm_name == "tms-prod-sev1-health-check"
      && aws_cloudwatch_metric_alarm.health[0].namespace == "AWS/Route53"
      && aws_cloudwatch_metric_alarm.health[0].metric_name == "HealthCheckStatus"
      && aws_cloudwatch_metric_alarm.health[0].treat_missing_data == "breaching"
      && aws_cloudwatch_metric_alarm.health[0].dimensions == tomap({ HealthCheckId = "11111111-2222-3333-4444-555555555555" })
      && aws_cloudwatch_metric_alarm.health[0].comparison_operator == "LessThanThreshold"
      && aws_cloudwatch_metric_alarm.health[0].threshold == 1
      && aws_cloudwatch_metric_alarm.health[0].alarm_actions == toset(["arn:aws:sns:us-east-1:123456789012:tms-alerts"])
      && aws_cloudwatch_metric_alarm.health[0].ok_actions == toset(["arn:aws:sns:us-east-1:123456789012:tms-alerts"])
    && length(aws_sns_topic_subscription.email_use1) == 1)
    error_message = "Health check lỗi thì báo mức nghiêm trọng qua SNS ở us-east-1"
  }
  assert {
    condition = (aws_cloudwatch_metric_alarm.wal_archive[0].alarm_name == "tms-prod-sev1-wal-archive"
      && aws_cloudwatch_metric_alarm.wal_archive[0].namespace == "TMS/Backup"
      && aws_cloudwatch_metric_alarm.wal_archive[0].metric_name == "WalArchiveAgeSeconds"
      && aws_cloudwatch_metric_alarm.wal_archive[0].dimensions == tomap({ Env = "prod" })
      && aws_cloudwatch_metric_alarm.wal_archive[0].threshold == 1800
      && aws_cloudwatch_metric_alarm.wal_archive[0].alarm_actions == toset(["arn:aws:sns:ap-southeast-1:123456789012:tms-alerts"])
      && aws_cloudwatch_metric_alarm.wal_archive[0].ok_actions == toset(["arn:aws:sns:ap-southeast-1:123456789012:tms-alerts"])
    && aws_cloudwatch_metric_alarm.wal_archive[0].treat_missing_data == "breaching")
    error_message = "WAL quá 30 phút chưa có bản mới, hoặc không đo được, thì báo mức nghiêm trọng"
  }
  # P17-T01c: việc dọn 03:00 không chạy thành công trong 48 giờ (tab 8, mức Thường); không có số đo cũng là lỗi
  assert {
    condition = (aws_cloudwatch_metric_alarm.cleanup_stale[0].alarm_name == "tms-prod-sev3-cleanup-stale"
      && aws_cloudwatch_metric_alarm.cleanup_stale[0].namespace == "TMS/App"
      && aws_cloudwatch_metric_alarm.cleanup_stale[0].metric_name == "tms.cleanup.runs.count"
      && aws_cloudwatch_metric_alarm.cleanup_stale[0].dimensions == tomap({ env = "prod", job = "technical" })
      && aws_cloudwatch_metric_alarm.cleanup_stale[0].statistic == "Sum"
      && aws_cloudwatch_metric_alarm.cleanup_stale[0].comparison_operator == "LessThanThreshold"
      && aws_cloudwatch_metric_alarm.cleanup_stale[0].threshold == 1
      && aws_cloudwatch_metric_alarm.cleanup_stale[0].period * aws_cloudwatch_metric_alarm.cleanup_stale[0].evaluation_periods == 172800
    && aws_cloudwatch_metric_alarm.cleanup_stale[0].treat_missing_data == "breaching")
    error_message = "Việc dọn dữ liệu không chạy thành công trong 48 giờ thì báo mức Thường"
  }
  assert {
    condition = (aws_cloudwatch_metric_alarm.consistency_stale[0].metric_name == "tms.consistency.runs.count"
      && aws_cloudwatch_metric_alarm.consistency_stale[0].dimensions == tomap({ env = "prod" })
      && aws_cloudwatch_metric_alarm.consistency_stale[0].statistic == "Sum"
      && aws_cloudwatch_metric_alarm.consistency_stale[0].comparison_operator == "LessThanThreshold"
      && aws_cloudwatch_metric_alarm.consistency_stale[0].threshold == 1
      && aws_cloudwatch_metric_alarm.consistency_stale[0].period * aws_cloudwatch_metric_alarm.consistency_stale[0].evaluation_periods == 172800
    && aws_cloudwatch_metric_alarm.consistency_stale[0].treat_missing_data == "breaching")
    error_message = "Kiểm tra nhất quán không chạy trọn vẹn trong 48 giờ thì báo mức Thường"
  }
}
