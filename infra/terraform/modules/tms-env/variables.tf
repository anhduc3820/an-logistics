variable "env" {
  description = "Môi trường: staging hoặc prod (khớp tms.env, đường dẫn /tms/{env}/)"
  type        = string

  validation {
    condition     = contains(["staging", "prod"], var.env)
    error_message = "env phải là staging hoặc prod"
  }
}

variable "region" {
  type    = string
  default = "ap-southeast-1"
}

variable "domain_name" {
  description = "Tên miền đầy đủ của môi trường, ví dụ tms.example.vn hoặc staging.tms.example.vn"
  type        = string
}

variable "zone_id" {
  description = "Hosted zone (đầu ra của global)"
  type        = string
}

variable "instance_type" {
  type = string
}

variable "vpc_cidr" {
  type = string
}

variable "bucket_prefix" {
  description = "Tiền tố duy nhất toàn cầu cho tên bucket: <tiền tố>-<env>-proofs|static|backups"
  type        = string
}

variable "ecr_registry" {
  type = string
}

variable "ecr_app_arn" {
  type = string
}

variable "ecr_postgres_arn" {
  type = string
}

variable "oidc_provider_arn" {
  description = "Nhà cung cấp OIDC của GitHub (đầu ra của global)"
  type        = string
}

# Kho tạo sau 15/07/2026 nên "sub" của OIDC mang cả ID chủ kho và ID kho (dạng bất biến của GitHub).
# Chuyển kho sang chủ khác hoặc tạo lại kho thì đổi giá trị này.
variable "github_oidc_repository" {
  description = "Phần repo trong claim sub: <chủ>@<id chủ>/<kho>@<id kho>"
  type        = string
  default     = "anhduc3820@78919434/an-logistics@1473494776"
}

variable "staging_static_bucket" {
  description = "Chỉ prod cần: bucket static của staging để lấy đúng gói phát hành đã chạy ở staging"
  type        = string
  default     = null
}

# Bộ nhớ (tab 1 § Ngân sách bộ nhớ). Mặc định là mức A trên t4g.medium; staging đặt thấp hơn.
variable "java_xmx" {
  type    = string
  default = "768m"
}

variable "pg_shared_buffers" {
  type    = string
  default = "1GB"
}

variable "redis_maxmemory" {
  type    = string
  default = "128mb"
}

variable "alarm_email" {
  description = "Email người vận hành nhận cảnh báo"
  type        = string
}

# Trạng thái của tích hợp ngoài (ENG-504): không có mặc định, mỗi môi trường phải viết rõ. Khoá bí mật đi kèm đặt bằng
# tay trong SSM (docs/runbooks/deploy.md). Cùng tập giá trị với FakeAdapterGuard của ứng dụng.
variable "push_sender" {
  description = "Thông báo đẩy"
  type        = string

  validation {
    condition     = contains(var.env == "prod" ? ["none", "webpush"] : ["none", "webpush", "memory"], var.push_sender)
    error_message = "push_sender phải là none, webpush; memory chỉ dùng ở staging"
  }
}

variable "mail_sender" {
  description = "Email cho khách hàng (ADR-28)"
  type        = string

  validation {
    condition     = contains(var.env == "prod" ? ["none", "ses"] : ["none", "ses", "memory"], var.mail_sender)
    error_message = "mail_sender phải là none, ses; memory chỉ dùng ở staging"
  }
}

variable "tracking_provider" {
  description = "Nguồn vị trí thiết bị; nhà cung cấp thật chờ ADR-08"
  type        = string

  validation {
    condition     = contains(var.env == "prod" ? ["none"] : ["none", "simulated"], var.tracking_provider)
    error_message = "tracking_provider phải là none; simulated chỉ dùng ở staging"
  }
}

variable "geocoding_provider" {
  description = "Tìm địa chỉ (ADR-15)"
  type        = string

  validation {
    condition     = contains(var.env == "prod" ? ["none", "vietmap"] : ["none", "vietmap", "fake"], var.geocoding_provider)
    error_message = "geocoding_provider phải là none, vietmap; fake chỉ dùng ở staging"
  }
}
