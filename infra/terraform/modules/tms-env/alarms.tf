# Cảnh báo (tab 8 § Giám sát và cảnh báo): sev1 = nghiêm trọng, sev2 = cao; báo và báo hết đều gửi email qua SNS
# (riêng cảnh báo sao lưu thất bại không có thư báo hết).
# Ba cảnh báo còn lại của tab 8: REJECTED (P07), nguồn vị trí (P14), dọn dữ liệu (P17, cleanup_stale).
locals {
  alerts = [aws_sns_topic.alerts.arn]
}

resource "aws_cloudwatch_metric_alarm" "disk" {
  alarm_name          = "${local.name}-sev2-disk"
  alarm_description   = "Ổ đĩa dùng trên 80%"
  namespace           = "CWAgent"
  metric_name         = "disk_used_percent"
  dimensions          = { InstanceId = aws_instance.app.id, path = "/" }
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 1
  comparison_operator = "GreaterThanThreshold"
  threshold           = 80
  treat_missing_data  = "missing"
  alarm_actions       = local.alerts
  ok_actions          = local.alerts
}

resource "aws_cloudwatch_metric_alarm" "memory" {
  alarm_name          = "${local.name}-sev2-memory"
  alarm_description   = "Bộ nhớ dùng trên 90% trong 10 phút"
  namespace           = "CWAgent"
  metric_name         = "mem_used_percent"
  dimensions          = { InstanceId = aws_instance.app.id }
  statistic           = "Average"
  period              = 60
  evaluation_periods  = 10
  comparison_operator = "GreaterThanThreshold"
  threshold           = 90
  treat_missing_data  = "missing"
  alarm_actions       = local.alerts
  ok_actions          = local.alerts
}

# Số đo của ứng dụng (CloudWatchMetricsConfig). Ứng dụng tắt thì không có số: health check lo phần đó.
resource "aws_cloudwatch_metric_alarm" "events_failed" {
  alarm_name          = "${local.name}-sev2-events-failed"
  alarm_description   = "Có bản ghi sự kiện nghiệp vụ FAILED quá 10 phút"
  namespace           = "TMS/App"
  metric_name         = "tms.events.failed.value"
  dimensions          = { env = var.env }
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 1
  comparison_operator = "GreaterThanThreshold"
  threshold           = 0
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.alerts
  ok_actions          = local.alerts
}

resource "aws_cloudwatch_metric_alarm" "redis" {
  alarm_name          = "${local.name}-sev2-redis"
  alarm_description   = "Ứng dụng không kết nối được Redis quá 5 phút"
  namespace           = "TMS/App"
  metric_name         = "tms.redis.unavailable.value"
  dimensions          = { env = var.env }
  statistic           = "Minimum"
  period              = 60
  evaluation_periods  = 5
  comparison_operator = "GreaterThanOrEqualToThreshold"
  threshold           = 1
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.alerts
  ok_actions          = local.alerts
}

# Tỷ lệ sự kiện tài xế bị REJECTED vượt 1% trong 1 giờ (P07-T02, tab 8 § Giám sát và cảnh báo).
resource "aws_cloudwatch_metric_alarm" "driver_events_rejected" {
  alarm_name          = "${local.name}-sev2-driver-events-rejected"
  alarm_description   = "Tỷ lệ sự kiện tài xế bị REJECTED vượt 1% trong 1 giờ"
  evaluation_periods  = 1
  comparison_operator = "GreaterThanThreshold"
  threshold           = 1
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.alerts
  ok_actions          = local.alerts

  metric_query {
    id          = "rejected_rate"
    expression  = "IF((FILL(applied,0)+FILL(flagged,0)+FILL(dup,0)+FILL(conflict,0)+FILL(rejected,0)) > 0, 100 * FILL(rejected,0) / (FILL(applied,0)+FILL(flagged,0)+FILL(dup,0)+FILL(conflict,0)+FILL(rejected,0)), 0)"
    label       = "Tỷ lệ sự kiện tài xế REJECTED (%)"
    return_data = true
  }

  dynamic "metric_query" {
    for_each = {
      applied  = "APPLIED"
      flagged  = "APPLIED_WITH_FLAGS"
      dup      = "DUPLICATE"
      conflict = "CONFLICT"
      rejected = "REJECTED"
    }

    content {
      id = metric_query.key

      metric {
        namespace   = "TMS/App"
        metric_name = "tms.driver_events.received.count"
        period      = 3600
        stat        = "Sum"
        dimensions = {
          env    = var.env
          result = metric_query.value
        }
      }
    }
  }
}

# Toàn bộ nguồn vị trí thiết bị im 15 phút (tab 8). Số đo chỉ có khi đã bật nguồn (DevicePollJob), nên chưa gắn
# thiết bị hoặc ứng dụng tắt thì không báo.
resource "aws_cloudwatch_metric_alarm" "gps_silent" {
  alarm_name          = "${local.name}-sev2-gps-silent"
  alarm_description   = "Nguồn vị trí thiết bị không có dữ liệu mới trong 15 phút"
  namespace           = "TMS/App"
  metric_name         = "tms.tracking.positions.received.count"
  dimensions          = { env = var.env }
  statistic           = "Sum"
  period              = 900
  evaluation_periods  = 1
  comparison_operator = "LessThanThreshold"
  threshold           = 1
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.alerts
  ok_actions          = local.alerts
}

# Tỷ lệ 5xx đếm từ log truy cập của Caddy. Health check của Route 53 gọi liên tục nên không tính vào mẫu số.
locals {
  http_namespace = "TMS/Http/${var.env}"
  access_log     = "($.logger = \"http.log.access*\") && ($.request.uri != \"/actuator/health\")"
}

resource "aws_cloudwatch_log_metric_filter" "requests" {
  name           = "${local.name}-requests"
  log_group_name = aws_cloudwatch_log_group.container["caddy"].name
  pattern        = "{ ${local.access_log} }"

  metric_transformation {
    name      = "Requests"
    namespace = local.http_namespace
    value     = "1"
  }
}

resource "aws_cloudwatch_log_metric_filter" "errors" {
  name           = "${local.name}-5xx"
  log_group_name = aws_cloudwatch_log_group.container["caddy"].name
  pattern        = "{ ${local.access_log} && ($.status >= 500) }"

  metric_transformation {
    name      = "Errors5xx"
    namespace = local.http_namespace
    value     = "1"
  }
}

resource "aws_cloudwatch_metric_alarm" "http_5xx" {
  alarm_name          = "${local.name}-sev2-http-5xx"
  alarm_description   = "Trên 2% yêu cầu lỗi 5xx trong 5 phút"
  evaluation_periods  = 1
  comparison_operator = "GreaterThanThreshold"
  threshold           = 2
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.alerts
  ok_actions          = local.alerts

  metric_query {
    id          = "rate"
    expression  = "IF(total > 0, 100 * FILL(errors, 0) / total, 0)"
    label       = "Tỷ lệ 5xx (%)"
    return_data = true
  }

  dynamic "metric_query" {
    for_each = { total = "Requests", errors = "Errors5xx" }

    content {
      id = metric_query.key

      metric {
        namespace   = local.http_namespace
        metric_name = metric_query.value
        period      = 300
        stat        = "Sum"
      }
    }
  }
}

# Chỉ prod: staging tắt ban đêm nên không đo được WAL.
resource "aws_cloudwatch_metric_alarm" "wal_archive" {
  count = local.is_prod ? 1 : 0

  alarm_name          = "${local.name}-sev1-wal-archive"
  alarm_description   = "Quá 30 phút chưa đẩy được WAL mới, hoặc không đo được (RPO 15 phút)"
  namespace           = "TMS/Backup"
  metric_name         = "WalArchiveAgeSeconds"
  dimensions          = { Env = var.env }
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 2
  comparison_operator = "GreaterThanThreshold"
  threshold           = 1800
  treat_missing_data  = "breaching"
  alarm_actions       = local.alerts
  ok_actions          = local.alerts
}

# systemd chạy backup-failed.sh khi sao lưu full hoặc diff thất bại. Số đo chỉ có lúc lỗi nên thiếu là bình thường,
# và không có thư "hết báo": hết số đo không có nghĩa là đã sao lưu được.
resource "aws_cloudwatch_metric_alarm" "backup_failed" {
  alarm_name          = "${local.name}-sev2-backup-failed"
  alarm_description   = "Sao lưu full hoặc differential thất bại"
  namespace           = "TMS/Backup"
  metric_name         = "BackupFailed"
  dimensions          = { Env = var.env }
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 1
  comparison_operator = "GreaterThanOrEqualToThreshold"
  threshold           = 1
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.alerts
}

# Việc dọn 03:00 (tab 3, tab 7): ứng dụng tăng tms.cleanup.runs mỗi lần chạy xong. Không có số đo trong 48 giờ (hoặc
# ứng dụng tắt) cũng báo. Chỉ prod: staging tắt ban đêm nên việc 03:00 không chạy.
resource "aws_cloudwatch_metric_alarm" "cleanup_stale" {
  count = local.is_prod ? 1 : 0

  alarm_name          = "${local.name}-sev3-cleanup-stale"
  alarm_description   = "Việc dọn dữ liệu quá hạn không chạy thành công trong 48 giờ"
  namespace           = "TMS/App"
  metric_name         = "tms.cleanup.runs.count"
  dimensions          = { env = var.env, job = "technical" }
  statistic           = "Sum"
  period              = 86400
  evaluation_periods  = 2
  comparison_operator = "LessThanThreshold"
  threshold           = 1
  treat_missing_data  = "breaching"
  alarm_actions       = local.alerts
  ok_actions          = local.alerts
}

# Kiểm tra nhất quán 04:30 (tab 8). Số đo giữ giá trị của lần kiểm gần nhất, mất khi ứng dụng khởi động lại nên thiếu là
# bình thường; việc không chạy do consistency_stale lo. Mã bản ghi nằm trong log của ứng dụng.
resource "aws_cloudwatch_metric_alarm" "consistency" {
  for_each = toset(["pending_tasks", "cancelled_orders", "lost_orders", "trip_km", "shared_resources"])

  alarm_name          = "${local.name}-sev2-consistency-${replace(each.key, "_", "-")}"
  alarm_description   = "Kiểm tra nhất quán ban đêm ${each.key} tìm thấy bản ghi lệch"
  namespace           = "TMS/App"
  metric_name         = "tms.consistency.violations.value"
  dimensions          = { env = var.env, check = each.key }
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 1
  comparison_operator = "GreaterThanThreshold"
  threshold           = 0
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.alerts
  ok_actions          = local.alerts
}

# Chỉ prod, cùng lý do với cleanup_stale. Số đo chỉ tăng khi cả năm kiểm tra chạy xong.
resource "aws_cloudwatch_metric_alarm" "consistency_stale" {
  count = local.is_prod ? 1 : 0

  alarm_name          = "${local.name}-sev3-consistency-stale"
  alarm_description   = "Kiểm tra nhất quán ban đêm không chạy trọn vẹn trong 48 giờ"
  namespace           = "TMS/App"
  metric_name         = "tms.consistency.runs.count"
  dimensions          = { env = var.env }
  statistic           = "Sum"
  period              = 86400
  evaluation_periods  = 2
  comparison_operator = "LessThanThreshold"
  threshold           = 1
  treat_missing_data  = "breaching"
  alarm_actions       = local.alerts
  ok_actions          = local.alerts
}

# Số đo health check của Route 53 chỉ có ở us-east-1, nên cảnh báo và kênh SNS cũng ở đó.
resource "aws_sns_topic" "alerts_use1" {
  count    = local.is_prod ? 1 : 0
  provider = aws.use1

  name = "${local.name}-alerts"
}

resource "aws_sns_topic_subscription" "email_use1" {
  count    = local.is_prod ? 1 : 0
  provider = aws.use1

  topic_arn = aws_sns_topic.alerts_use1[0].arn
  protocol  = "email"
  endpoint  = var.alarm_email
}

# Health check đã tự đợi 2 lần lỗi liên tiếp (30 giây một lần, dns.tf) nên cảnh báo chỉ cần một điểm.
resource "aws_cloudwatch_metric_alarm" "health" {
  count    = local.is_prod ? 1 : 0
  provider = aws.use1

  alarm_name          = "${local.name}-sev1-health-check"
  alarm_description   = "Route 53 health check lỗi 2 lần liên tiếp"
  namespace           = "AWS/Route53"
  metric_name         = "HealthCheckStatus"
  dimensions          = { HealthCheckId = aws_route53_health_check.app[0].id }
  statistic           = "Minimum"
  period              = 60
  evaluation_periods  = 1
  comparison_operator = "LessThanThreshold"
  threshold           = 1
  treat_missing_data  = "breaching"
  alarm_actions       = [aws_sns_topic.alerts_use1[0].arn]
  ok_actions          = [aws_sns_topic.alerts_use1[0].arn]
}
