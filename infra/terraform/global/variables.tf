variable "region" {
  description = "Vùng AWS (tab 8: ap-southeast-1)"
  type        = string
  default     = "ap-southeast-1"
}

variable "domain_name" {
  description = "Tên miền của hệ thống, chốt ở M1. Hosted zone tạo cho đúng tên này."
  type        = string
}
