# Log container đẩy bằng log driver awslogs của Docker, mỗi dịch vụ một log group (Đ-33), giữ 30 ngày (tab 8).
resource "aws_cloudwatch_log_group" "container" {
  for_each = toset(["app", "caddy", "db", "redis"])

  name              = "/tms/${var.env}/${each.key}"
  retention_in_days = 30
}
