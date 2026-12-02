# Cảnh báo gửi email qua SNS tới người vận hành (tab 8). AWS gửi thư xác nhận, người nhận phải bấm đồng ý.
resource "aws_sns_topic" "alerts" {
  name = "${local.name}-alerts"
}

resource "aws_sns_topic_subscription" "email" {
  topic_arn = aws_sns_topic.alerts.arn
  protocol  = "email"
  endpoint  = var.alarm_email
}
