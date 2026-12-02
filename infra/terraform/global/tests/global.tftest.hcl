# Thứ dùng chung hai môi trường (tab 8 § Tài nguyên AWS, ADR-10). Chạy không cần tài khoản AWS.
mock_provider "aws" {}

variables {
  domain_name = "tms.example.vn"
  alarm_email = "alerts@example.com"
}

run "ecr_app_keeps_20_images" {
  command = plan

  assert {
    condition     = aws_ecr_repository.app.name == "tms-app"
    error_message = "Kho ảnh ứng dụng phải tên tms-app"
  }
  assert {
    condition = (jsondecode(aws_ecr_lifecycle_policy.app.policy).rules[0].selection.countType == "imageCountMoreThan"
    && jsondecode(aws_ecr_lifecycle_policy.app.policy).rules[0].selection.countNumber == 20)
    error_message = "tms-app giữ đúng 20 ảnh gần nhất"
  }
}

run "ecr_app_tags_immutable_and_scanned" {
  command = plan

  assert {
    condition     = aws_ecr_repository.app.image_tag_mutability == "IMMUTABLE"
    error_message = "Tag tms-app là mã commit, không được ghi đè"
  }
  assert {
    condition     = aws_ecr_repository.app.image_scanning_configuration[0].scan_on_push
    error_message = "tms-app phải quét khi đẩy"
  }
}

run "ecr_postgres_keeps_10_images" {
  command = plan

  assert {
    condition     = aws_ecr_repository.postgres.name == "tms-postgres"
    error_message = "Kho ảnh cơ sở dữ liệu phải tên tms-postgres (compose, tab 8)"
  }
  assert {
    condition     = jsondecode(aws_ecr_lifecycle_policy.postgres.policy).rules[0].selection.countNumber == 10
    error_message = "tms-postgres giữ 10 ảnh"
  }
  assert {
    condition     = aws_ecr_repository.postgres.image_tag_mutability == "IMMUTABLE"
    error_message = "Tag theo mã băm nội dung, không ghi đè"
  }
}

run "ecr_encrypted" {
  command = plan

  assert {
    condition = (aws_ecr_repository.app.encryption_configuration[0].encryption_type == "AES256"
    && aws_ecr_repository.postgres.encryption_configuration[0].encryption_type == "AES256")
    error_message = "Hai kho ECR phải mã hoá"
  }
}

run "oidc_provider_targets_github" {
  command = plan

  assert {
    condition     = aws_iam_openid_connect_provider.github.url == "https://token.actions.githubusercontent.com"
    error_message = "Sai địa chỉ OIDC của GitHub Actions"
  }
  assert {
    condition     = toset(aws_iam_openid_connect_provider.github.client_id_list) == toset(["sts.amazonaws.com"])
    error_message = "Chỉ nhận audience sts.amazonaws.com"
  }
}

run "zone_matches_domain" {
  command = plan

  assert {
    condition     = aws_route53_zone.main.name == "tms.example.vn"
    error_message = "Hosted zone phải đúng tên miền"
  }
}

run "budget_alerts_at_80_and_100" {
  command = plan

  assert {
    condition = (toset([for n in aws_budgets_budget.monthly.notification : n.threshold]) == toset([80, 100])
      && alltrue([for n in aws_budgets_budget.monthly.notification : n.threshold_type == "PERCENTAGE" && n.notification_type == "ACTUAL"])
    && aws_budgets_budget.monthly.limit_amount == "75")
    error_message = "Cảnh báo ở 80% và 100% mức ước tính hằng tháng"
  }
  assert {
    condition     = aws_budgets_budget.monthly.cost_types[0].include_credit == false
    error_message = "Tính trước khi trừ credit, nếu không tài khoản còn credit sẽ không bao giờ báo"
  }
}
