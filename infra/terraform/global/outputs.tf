# Chép các giá trị này vào terraform.tfvars của envs/staging và envs/prod.
output "zone_id" {
  value = aws_route53_zone.main.zone_id
}

output "name_servers" {
  description = "Trỏ tên miền (tại nơi đăng ký) về các máy chủ tên này."
  value       = aws_route53_zone.main.name_servers
}

output "ecr_app_arn" {
  value = aws_ecr_repository.app.arn
}

output "ecr_postgres_arn" {
  value = aws_ecr_repository.postgres.arn
}

output "ecr_registry" {
  description = "Địa chỉ registry (phần trước dấu / của URL kho)."
  value       = split("/", aws_ecr_repository.app.repository_url)[0]
}

output "oidc_provider_arn" {
  value = aws_iam_openid_connect_provider.github.arn
}
