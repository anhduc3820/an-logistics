variable "region" {
  type    = string
  default = "ap-southeast-1"
}

variable "domain_name" {
  description = "Tên miền đầy đủ của môi trường này"
  type        = string
}

variable "zone_id" {
  description = "Đầu ra zone_id của global"
  type        = string
}

variable "bucket_prefix" {
  description = "Tiền tố duy nhất toàn cầu cho tên bucket"
  type        = string
}

variable "ecr_registry" {
  description = "Đầu ra ecr_registry của global"
  type        = string
}

variable "ecr_app_arn" {
  description = "Đầu ra ecr_app_arn của global"
  type        = string
}

variable "ecr_postgres_arn" {
  description = "Đầu ra ecr_postgres_arn của global"
  type        = string
}

variable "oidc_provider_arn" {
  description = "Đầu ra oidc_provider_arn của global"
  type        = string
}

variable "staging_static_bucket" {
  description = "Bucket static của staging (đầu ra buckets.static của staging)"
  type        = string
}

variable "alarm_email" {
  description = "Email người vận hành nhận cảnh báo"
  type        = string
}
