# staging chỉ chạy 7:00–19:00 ngày làm việc (tab 8 § Môi trường).
locals {
  power_schedule = local.is_prod ? {} : {
    start = { cron = "cron(0 7 ? * MON-FRI *)", action = "startInstances" }
    stop  = { cron = "cron(0 19 ? * MON-FRI *)", action = "stopInstances" }
  }
}

resource "aws_iam_role" "scheduler" {
  count = local.is_prod ? 0 : 1

  name = "${local.name}-scheduler"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "scheduler.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role_policy" "scheduler" {
  count = local.is_prod ? 0 : 1

  name = "power"
  role = aws_iam_role.scheduler[0].id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["ec2:StartInstances", "ec2:StopInstances"]
      Resource = aws_instance.app.arn
    }]
  })
}

resource "aws_scheduler_schedule" "power" {
  for_each = local.power_schedule

  name                         = "${local.name}-${each.key}"
  schedule_expression          = each.value.cron
  schedule_expression_timezone = "Asia/Ho_Chi_Minh"

  flexible_time_window {
    mode = "OFF"
  }

  target {
    arn      = "arn:aws:scheduler:::aws-sdk:ec2:${each.value.action}"
    role_arn = aws_iam_role.scheduler[0].arn
    input    = jsonencode({ InstanceIds = [aws_instance.app.id] })
  }
}
