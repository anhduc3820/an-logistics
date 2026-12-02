# Cảnh báo chi phí 80% và 100% mức ước tính (tab 8). Một ngân sách cho cả tài khoản: tài khoản chỉ chạy TMS,
# và không phụ thuộc việc bật tag chi phí.
resource "aws_budgets_budget" "monthly" {
  name         = "tms-monthly"
  budget_type  = "COST"
  limit_amount = tostring(var.monthly_budget_usd)
  limit_unit   = "USD"
  time_unit    = "MONTHLY"

  # Tính trước khi trừ credit: tài khoản còn credit vẫn được báo.
  cost_types {
    include_credit = false
  }

  dynamic "notification" {
    for_each = toset([80, 100])

    content {
      comparison_operator        = "GREATER_THAN"
      notification_type          = "ACTUAL"
      threshold                  = notification.value
      threshold_type             = "PERCENTAGE"
      subscriber_email_addresses = [var.alarm_email]
    }
  }
}
