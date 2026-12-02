variable "region" {
  description = "Vùng AWS (tab 8: ap-southeast-1)"
  type        = string
  default     = "ap-southeast-1"
}

variable "domain_name" {
  description = "Tên miền của hệ thống, chốt ở M1. Hosted zone tạo cho đúng tên này."
  type        = string
}

variable "alarm_email" {
  description = "Email nhận cảnh báo chi phí"
  type        = string
}

variable "monthly_budget_usd" {
  description = "Mức ước tính hằng tháng của cả tài khoản (tab 8: 60–75 USD)"
  type        = number
  default     = 75
}
