# Mạng, máy, IAM, DNS, lịch tắt/bật và vai trò triển khai của một môi trường (tab 8, ADR-10).
mock_provider "aws" {}

mock_provider "aws" {
  alias = "use1"
}

override_data {
  target = data.aws_caller_identity.current
  values = { account_id = "123456789012" }
}

override_data {
  target = data.aws_ssm_parameter.al2023_arm64
  values = { insecure_value = "ami-0123456789abcdef0" }
}

variables {
  env               = "staging"
  domain_name       = "staging.tms.example.vn"
  zone_id           = "Z0000000000000"
  instance_type     = "t4g.small"
  vpc_cidr          = "10.20.0.0/16"
  alarm_email       = "alerts@example.com"
  bucket_prefix     = "example-tms"
  ecr_registry      = "123456789012.dkr.ecr.ap-southeast-1.amazonaws.com"
  ecr_app_arn       = "arn:aws:ecr:ap-southeast-1:123456789012:repository/tms-app"
  ecr_postgres_arn  = "arn:aws:ecr:ap-southeast-1:123456789012:repository/tms-postgres"
  oidc_provider_arn = "arn:aws:iam::123456789012:oidc-provider/token.actions.githubusercontent.com"

  push_sender        = "none"
  mail_sender        = "none"
  tracking_provider  = "none"
  geocoding_provider = "none"
}

run "security_group_only_80_and_443" {
  command = plan

  assert {
    condition     = toset([for r in aws_security_group.app.ingress : "${r.protocol}:${r.from_port}-${r.to_port}"]) == toset(["tcp:80-80", "tcp:443-443"])
    error_message = "Chỉ mở 80 và 443, không mở 22 (tab 8)"
  }
}

run "instance_hardening" {
  command = plan

  assert {
    condition = (aws_instance.app.metadata_options[0].http_tokens == "required"
    && aws_instance.app.metadata_options[0].http_put_response_hop_limit == 2)
    error_message = "IMDSv2 bắt buộc, hop limit 2 để container lấy được quyền của vai trò máy"
  }
  assert {
    condition = (aws_instance.app.root_block_device[0].volume_type == "gp3"
      && aws_instance.app.root_block_device[0].volume_size == 60
    && aws_instance.app.root_block_device[0].encrypted)
    error_message = "EBS gp3 60 GB mã hoá"
  }
  assert {
    condition     = strcontains(data.aws_ssm_parameter.al2023_arm64.name, "al2023") && endswith(data.aws_ssm_parameter.al2023_arm64.name, "arm64")
    error_message = "AMI Amazon Linux 2023 ARM64"
  }
  assert {
    condition     = aws_instance.app.instance_type == "t4g.small" && aws_instance.app.tags["env"] == "staging"
    error_message = "staging dùng t4g.small và có tag env"
  }
  assert {
    condition     = !aws_instance.app.disable_api_termination && aws_instance.app.root_block_device[0].delete_on_termination
    error_message = "staging được huỷ để dựng lại"
  }
}

run "prod_is_medium_and_protected" {
  command = plan

  variables {
    env                   = "prod"
    domain_name           = "tms.example.vn"
    instance_type         = "t4g.medium"
    staging_static_bucket = "example-tms-staging-static"
  }

  assert {
    condition     = aws_instance.app.instance_type == "t4g.medium"
    error_message = "prod dùng t4g.medium"
  }
  assert {
    condition     = aws_instance.app.disable_api_termination && !aws_instance.app.root_block_device[0].delete_on_termination
    error_message = "Máy prod không được huỷ nhầm; ổ chứa DB giữ lại"
  }
  assert {
    condition = (length(aws_route53_health_check.app) == 1
      && aws_route53_health_check.app[0].type == "HTTPS"
      && aws_route53_health_check.app[0].resource_path == "/actuator/health"
      && aws_route53_health_check.app[0].request_interval == 30
    && aws_route53_health_check.app[0].failure_threshold == 2)
    error_message = "Health check HTTPS /actuator/health mỗi 30 giây, 2 lần liên tiếp (tab 8)"
  }
  assert {
    condition     = length(aws_scheduler_schedule.power) == 0
    error_message = "prod chạy liên tục"
  }
  assert {
    condition     = jsondecode(aws_iam_role.deploy.assume_role_policy).Statement[0].Condition.StringEquals["token.actions.githubusercontent.com:sub"] == "repo:anhduc3820@78919434/an-logistics@1473494776:environment:production"
    error_message = "Vai trò triển khai prod chỉ nhận từ môi trường production của GitHub"
  }
  assert {
    condition = anytrue([for s in jsondecode(aws_iam_role_policy.deploy.policy).Statement :
    contains(flatten([s.Action]), "ec2:CreateSnapshot")])
    error_message = "prod chụp snapshot trước khi triển khai"
  }
  assert {
    condition = one([for s in jsondecode(aws_iam_role_policy.deploy.policy).Statement :
    s.Condition.StringEquals["aws:ResourceTag/Snapshot"] if contains(flatten([s.Action]), "ec2:DeleteSnapshot")]) == "pre-deploy"
    error_message = "Chỉ được xoá snapshot do chính bước triển khai tạo"
  }
  assert {
    condition = alltrue([for a in ["s3:GetObject", "s3:GetObjectTagging"] : contains(flatten([for s in jsondecode(aws_iam_role_policy.deploy.policy).Statement :
    s.Action if s.Sid == "ReadStagingReleaseBundle"]), a)])
    error_message = "Chép gói giữa hai bucket (multipart) cần đọc cả tag của đối tượng nguồn"
  }
  assert {
    condition = !anytrue([for s in jsondecode(aws_iam_role_policy.deploy.policy).Statement :
    contains(flatten([s.Action]), "ecr:PutImage")])
    error_message = "prod không build, không đẩy ảnh"
  }
}

run "staging_schedule_and_no_health_check" {
  command = plan

  assert {
    condition     = length(aws_route53_health_check.app) == 0
    error_message = "staging tắt ban đêm nên không có health check"
  }
  assert {
    condition = (aws_scheduler_schedule.power["stop"].schedule_expression == "cron(0 19 ? * MON-FRI *)"
      && aws_scheduler_schedule.power["start"].schedule_expression == "cron(0 7 ? * MON-FRI *)"
      && aws_scheduler_schedule.power["stop"].schedule_expression_timezone == "Asia/Ho_Chi_Minh"
    && aws_scheduler_schedule.power["start"].schedule_expression_timezone == "Asia/Ho_Chi_Minh")
    error_message = "staging chạy 7:00–19:00 ngày làm việc, giờ Việt Nam"
  }
  assert {
    condition = (aws_scheduler_schedule.power["stop"].target[0].arn == "arn:aws:scheduler:::aws-sdk:ec2:stopInstances"
    && aws_scheduler_schedule.power["start"].target[0].arn == "arn:aws:scheduler:::aws-sdk:ec2:startInstances")
    error_message = "Lịch phải tắt và bật đúng máy EC2"
  }
  assert {
    condition     = jsondecode(aws_iam_role.deploy.assume_role_policy).Statement[0].Condition.StringEquals["token.actions.githubusercontent.com:sub"] == "repo:anhduc3820@78919434/an-logistics@1473494776:ref:refs/heads/master"
    error_message = "Vai trò triển khai staging chỉ nhận từ nhánh master"
  }
  assert {
    condition     = jsondecode(aws_iam_role.deploy.assume_role_policy).Statement[0].Condition.StringEquals["token.actions.githubusercontent.com:aud"] == "sts.amazonaws.com"
    error_message = "Thiếu điều kiện audience"
  }
}

run "instance_role_is_least_privilege" {
  command = plan

  assert {
    condition = alltrue([for s in jsondecode(aws_iam_role_policy.instance.policy).Statement :
      s.Effect != "Allow" || !contains(flatten([s.Resource]), "*")
    || contains(["EcrLogin", "Metrics"], s.Sid)])
    error_message = "Chỉ đăng nhập ECR và đẩy số đo được dùng Resource *"
  }
  assert {
    condition = alltrue(flatten([for s in jsondecode(aws_iam_role_policy.instance.policy).Statement :
    [for a in flatten([s.Action]) : a != "*" && !startswith(a, "iam:") && !startswith(a, "ec2:")]]))
    error_message = "Vai trò máy không được quản trị IAM/EC2"
  }
  assert {
    condition = toset(one([for s in jsondecode(aws_iam_role_policy.instance.policy).Statement : s.Resource if s.Sid == "OwnParameters"])) == toset([
      "arn:aws:ssm:ap-southeast-1:123456789012:parameter/tms/staging",
      "arn:aws:ssm:ap-southeast-1:123456789012:parameter/tms/staging/*",
    ])
    error_message = "Chỉ đọc tham số của môi trường mình"
  }
  assert {
    condition = (one([for s in jsondecode(aws_iam_role_policy.instance.policy).Statement : s.Effect if s.Sid == "DenyOtherParameters"]) == "Deny"
      && toset(one([for s in jsondecode(aws_iam_role_policy.instance.policy).Statement : s.NotResource if s.Sid == "DenyOtherParameters"])) == toset([
        "arn:aws:ssm:ap-southeast-1:123456789012:parameter/tms/staging",
        "arn:aws:ssm:ap-southeast-1:123456789012:parameter/tms/staging/*",
    ]))
    error_message = "AmazonSSMManagedInstanceCore cho đọc mọi tham số; phải chặn tham số môi trường khác"
  }
  assert {
    condition = alltrue(flatten([for s in jsondecode(aws_iam_role_policy.instance.policy).Statement :
    [for r in flatten([try(s.Resource, [])]) : !startswith(r, "arn:aws:s3:::") || startswith(r, "arn:aws:s3:::example-tms-staging-")]]))
    error_message = "Chỉ ba bucket của môi trường"
  }
  assert {
    condition     = aws_iam_role_policy_attachment.instance_ssm.policy_arn == "arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore"
    error_message = "Vào máy bằng Session Manager"
  }
}

run "dns_and_config_parameters" {
  command = plan

  variables {
    tracking_provider = "simulated" # staging được dùng bản giả lập
  }

  override_resource {
    target          = aws_eip.app
    values          = { public_ip = "203.0.113.10" }
    override_during = plan
  }

  assert {
    condition     = aws_route53_record.app.type == "A" && aws_route53_record.app.name == "staging.tms.example.vn" && toset(aws_route53_record.app.records) == toset(["203.0.113.10"])
    error_message = "Bản ghi A trỏ Elastic IP"
  }
  assert {
    condition     = alltrue([for p in aws_ssm_parameter.config : p.type == "String" && startswith(p.name, "/tms/staging/config/")])
    error_message = "Terraform chỉ ghi cấu hình không bí mật dưới /tms/{env}/config/"
  }
  assert {
    condition = { for k in ["push-sender", "mail-sender", "tracking-provider", "geocoding-provider"] : k => aws_ssm_parameter.config[k].value } == {
      push-sender        = "none"
      mail-sender        = "none"
      tracking-provider  = "simulated"
      geocoding-provider = "none"
    }
    error_message = "Trạng thái của bốn tích hợp nằm trong SSM (ENG-504)"
  }
  assert {
    condition     = aws_ssm_parameter.db_url.name == "/tms/staging/config/db-url" && aws_ssm_parameter.db_url.type == "String"
    error_message = "DB_URL nằm trong SSM để lên mức B chỉ đổi tham số (tab 8)"
  }
}

run "env_is_validated" {
  command = plan

  variables {
    env = "dev"
  }

  expect_failures = [var.env]
}

run "deploy_permissions_are_scoped" {
  command = plan

  assert {
    condition = anytrue([for s in jsondecode(aws_iam_role_policy.deploy.policy).Statement :
      contains(flatten([s.Action]), "ssm:SendCommand")
    && try(s.Condition.StringEquals["ssm:resourceTag/env"], "") == "staging"])
    error_message = "Chỉ được gửi lệnh tới máy có tag env của môi trường này"
  }
  assert {
    condition = alltrue([for s in jsondecode(aws_iam_role_policy.deploy.policy).Statement :
      !contains(flatten([s.Action]), "ecr:PutImage")
      || toset(flatten([s.Resource])) == toset([
        "arn:aws:ecr:ap-southeast-1:123456789012:repository/tms-app",
        "arn:aws:ecr:ap-southeast-1:123456789012:repository/tms-postgres",
    ])])
    error_message = "Chỉ đẩy vào hai kho của hệ thống"
  }
}

run "elastic_ip_on_instance" {
  command = plan

  override_resource {
    target          = aws_instance.app
    values          = { id = "i-0123456789abcdef0" }
    override_during = plan
  }

  assert {
    condition     = aws_eip.app.instance == "i-0123456789abcdef0"
    error_message = "Elastic IP gắn vào máy ứng dụng"
  }
}

run "ses_identity_dkim_and_send_only_from_own_domain" {
  command = plan

  assert {
    condition     = aws_sesv2_email_identity.domain.email_identity == "staging.tms.example.vn"
    error_message = "SES xác thực đúng tên miền của môi trường (ADR-28)"
  }
  assert {
    condition     = length(aws_route53_record.ses_dkim) == 3
    error_message = "Ba bản ghi CNAME DKIM"
  }
  assert {
    condition     = aws_route53_record.ses_dmarc.name == "_dmarc.staging.tms.example.vn" && startswith(one(aws_route53_record.ses_dmarc.records), "v=DMARC1")
    error_message = "Có bản ghi DMARC"
  }
  assert {
    condition     = startswith(one(aws_route53_record.ses_mail_from_spf.records), "v=spf1 include:amazonses.com")
    error_message = "SPF cho tên miền MAIL FROM"
  }
  assert {
    condition = one([for s in jsondecode(aws_iam_role_policy.instance.policy).Statement :
    s.Condition.StringLike["ses:FromAddress"] if s.Sid == "SendCustomerEmail"]) == "*@staging.tms.example.vn"
    error_message = "Máy chỉ được gửi thư từ địa chỉ của tên miền môi trường"
  }
  assert {
    condition = one([for s in jsondecode(aws_iam_role_policy.instance.policy).Statement :
    s.Resource if s.Sid == "SendCustomerEmail"]) == "arn:aws:ses:ap-southeast-1:123456789012:identity/staging.tms.example.vn"
    error_message = "Quyền gửi giới hạn theo identity của môi trường"
  }
}

run "prod_refuses_fake_integrations" {
  command = plan

  variables {
    env                   = "prod"
    staging_static_bucket = "example-tms-staging-static"
    push_sender           = "memory"
    mail_sender           = "memory"
    tracking_provider     = "simulated"
    geocoding_provider    = "fake"
  }

  expect_failures = [var.push_sender, var.mail_sender, var.tracking_provider, var.geocoding_provider]
}
