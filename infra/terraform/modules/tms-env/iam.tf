# Vai trò máy tối thiểu (tab 8): đọc /tms/{env}/*, đọc/ghi đúng ba bucket, đẩy log và số đo, kéo ảnh ECR.
resource "aws_iam_role" "instance" {
  name = "${local.name}-instance"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "ec2.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_instance_profile" "instance" {
  name = "${local.name}-instance"
  role = aws_iam_role.instance.name
}

# Session Manager và Run Command (không mở cổng 22).
resource "aws_iam_role_policy_attachment" "instance_ssm" {
  role       = aws_iam_role.instance.name
  policy_arn = "arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore"
}

resource "aws_iam_role_policy" "instance" {
  name = "tms"
  role = aws_iam_role.instance.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid      = "OwnParameters"
        Effect   = "Allow"
        Action   = ["ssm:GetParameter", "ssm:GetParameters", "ssm:GetParametersByPath"]
        Resource = local.parameter_arns
      },
      {
        # Chính sách quản lý sẵn của SSM cho đọc mọi tham số; chặn mọi thứ ngoài môi trường này.
        Sid         = "DenyOtherParameters"
        Effect      = "Deny"
        Action      = ["ssm:GetParameter", "ssm:GetParameters", "ssm:GetParametersByPath", "ssm:GetParameterHistory"]
        NotResource = local.parameter_arns
      },
      {
        Sid      = "ListOwnBuckets"
        Effect   = "Allow"
        Action   = ["s3:ListBucket", "s3:GetBucketLocation", "s3:ListBucketMultipartUploads"]
        Resource = values(local.bucket_arns)
      },
      {
        Sid    = "ReadWriteOwnObjects"
        Effect = "Allow"
        # DeleteObject: pgBackRest xoá bản hết hạn, việc dọn dữ liệu xoá ảnh quá hạn. Bucket bật versioning.
        Action = [
          "s3:GetObject", "s3:PutObject", "s3:DeleteObject",
          "s3:AbortMultipartUpload", "s3:ListMultipartUploadParts",
        ]
        Resource = [for arn in values(local.bucket_arns) : "${arn}/*"]
      },
      {
        # prod chạy đúng gói lấy từ bucket staging: máy chỉ được đọc, chỉ vai trò triển khai được ghi.
        Sid      = "ProtectReleases"
        Effect   = "Deny"
        Action   = ["s3:PutObject", "s3:DeleteObject", "s3:DeleteObjectVersion"]
        Resource = "${local.bucket_arns.static}/releases/*"
      },
      {
        # Chỉ gửi từ địa chỉ của tên miền môi trường này (ADR-28).
        Sid       = "SendCustomerEmail"
        Effect    = "Allow"
        Action    = ["ses:SendEmail"]
        Resource  = "arn:aws:ses:${var.region}:${local.account}:identity/${var.domain_name}"
        Condition = {
          StringLike = { "ses:FromAddress" = "*@${var.domain_name}" }
        }
      },
      {
        Sid      = "EcrLogin"
        Effect   = "Allow"
        Action   = ["ecr:GetAuthorizationToken"]
        Resource = "*"
      },
      {
        Sid      = "EcrPull"
        Effect   = "Allow"
        Action   = ["ecr:BatchGetImage", "ecr:GetDownloadUrlForLayer", "ecr:BatchCheckLayerAvailability"]
        Resource = [var.ecr_app_arn, var.ecr_postgres_arn]
      },
      {
        Sid      = "ContainerLogs"
        Effect   = "Allow"
        Action   = ["logs:CreateLogStream", "logs:PutLogEvents", "logs:DescribeLogStreams"]
        Resource = ["arn:aws:logs:${var.region}:${local.account}:log-group:/tms/${var.env}/*"]
      },
      {
        Sid      = "Metrics"
        Effect   = "Allow"
        Action   = ["cloudwatch:PutMetricData"]
        Resource = "*"
        Condition = {
          StringEquals = { "cloudwatch:namespace" = ["CWAgent", "TMS/App", "TMS/Backup"] }
        }
      },
    ]
  })
}
