# Vai trò mà GitHub Actions nhận qua OIDC (tab 8 § Quy trình CI/CD).
# staging: chỉ nhánh master; prod: chỉ job chạy trong môi trường "production" (có người duyệt).
locals {
  github_subject = local.is_prod ? "repo:${var.github_oidc_repository}:environment:production" : "repo:${var.github_oidc_repository}:ref:refs/heads/master"

  instance_arns = "arn:aws:ec2:${var.region}:${local.account}:instance/*"
  release_arns  = "${local.bucket_arns.static}/releases/*"

  deploy_common = [
    {
      Sid      = "EcrLogin"
      Effect   = "Allow"
      Action   = ["ecr:GetAuthorizationToken"]
      Resource = "*"
    },
    {
      Sid      = "RunDeployScriptDocument"
      Effect   = "Allow"
      Action   = ["ssm:SendCommand"]
      Resource = "arn:aws:ssm:${var.region}::document/AWS-RunShellScript"
    },
    {
      Sid       = "RunDeployScriptOnOwnInstance"
      Effect    = "Allow"
      Action    = ["ssm:SendCommand"]
      Resource  = local.instance_arns
      Condition = { StringEquals = { "ssm:resourceTag/env" = var.env } }
    },
    {
      # Các thao tác đọc này không giới hạn được theo tài nguyên.
      Sid      = "ReadCommandAndInstanceState"
      Effect   = "Allow"
      Action   = ["ssm:GetCommandInvocation", "ssm:ListCommandInvocations", "ssm:DescribeInstanceInformation", "ec2:DescribeInstances"]
      Resource = "*"
    },
    {
      Sid      = "ReleaseBundle"
      Effect   = "Allow"
      Action   = ["s3:GetObject", "s3:PutObject"]
      Resource = local.release_arns
    },
  ]

  deploy_staging = [
    {
      Sid    = "PushImages"
      Effect = "Allow"
      Action = [
        "ecr:BatchCheckLayerAvailability", "ecr:InitiateLayerUpload", "ecr:UploadLayerPart",
        "ecr:CompleteLayerUpload", "ecr:PutImage", "ecr:BatchGetImage", "ecr:GetDownloadUrlForLayer",
        "ecr:DescribeImages",
      ]
      Resource = [var.ecr_app_arn, var.ecr_postgres_arn]
    },
    {
      # Merge ngoài 7:00–19:00: bật máy, triển khai, tắt lại.
      Sid       = "PowerForDeploy"
      Effect    = "Allow"
      Action    = ["ec2:StartInstances", "ec2:StopInstances"]
      Resource  = local.instance_arns
      Condition = { StringEquals = { "aws:ResourceTag/env" = var.env } }
    },
  ]

  deploy_prod = [
    {
      Sid      = "CheckImages"
      Effect   = "Allow"
      Action   = ["ecr:DescribeImages", "ecr:BatchGetImage"]
      Resource = [var.ecr_app_arn, var.ecr_postgres_arn]
    },
    {
      # GetObjectTagging: aws s3 cp chép multipart giữa hai bucket đọc cả tag.
      Sid      = "ReadStagingReleaseBundle"
      Effect   = "Allow"
      Action   = ["s3:GetObject", "s3:GetObjectTagging"]
      Resource = "arn:aws:s3:::${coalesce(var.staging_static_bucket, "unset")}/releases/*"
    },
    {
      Sid       = "SnapshotBeforeDeploy"
      Effect    = "Allow"
      Action    = ["ec2:CreateSnapshot"]
      Resource  = "arn:aws:ec2:${var.region}:${local.account}:volume/*"
      Condition = { StringEquals = { "aws:ResourceTag/env" = var.env } }
    },
    {
      Sid      = "SnapshotResource"
      Effect   = "Allow"
      Action   = ["ec2:CreateSnapshot"]
      Resource = "arn:aws:ec2:${var.region}::snapshot/*"
    },
    {
      Sid      = "ListSnapshots"
      Effect   = "Allow"
      Action   = ["ec2:DescribeSnapshots"]
      Resource = "*"
    },
    {
      # Chỉ xoá bản do chính bước triển khai tạo; bản hằng ngày do DLM quản.
      Sid       = "PrunePreDeploySnapshots"
      Effect    = "Allow"
      Action    = ["ec2:DeleteSnapshot"]
      Resource  = "arn:aws:ec2:${var.region}::snapshot/*"
      Condition = { StringEquals = { "aws:ResourceTag/Snapshot" = "pre-deploy", "aws:ResourceTag/env" = var.env } }
    },
    {
      Sid       = "TagNewSnapshot"
      Effect    = "Allow"
      Action    = ["ec2:CreateTags"]
      Resource  = "arn:aws:ec2:${var.region}::snapshot/*"
      Condition = { StringEquals = { "ec2:CreateAction" = "CreateSnapshot" } }
    },
  ]
}

resource "aws_iam_role" "deploy" {
  name = "${local.name}-deploy"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Federated = var.oidc_provider_arn }
      Action    = "sts:AssumeRoleWithWebIdentity"
      Condition = {
        StringEquals = {
          "token.actions.githubusercontent.com:aud" = "sts.amazonaws.com"
          "token.actions.githubusercontent.com:sub" = local.github_subject
        }
      }
    }]
  })
}

resource "aws_iam_role_policy" "deploy" {
  name = "deploy"
  role = aws_iam_role.deploy.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = concat(
      local.deploy_common,
      [for statement in local.deploy_prod : statement if local.is_prod],
      [for statement in local.deploy_staging : statement if !local.is_prod],
    )
  })

  lifecycle {
    precondition {
      condition     = !local.is_prod || var.staging_static_bucket != null
      error_message = "prod cần staging_static_bucket để lấy gói phát hành đã chạy ở staging"
    }
  }
}
