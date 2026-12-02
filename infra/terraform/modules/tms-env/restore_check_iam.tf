# Máy tạm của ops/restore-check: chỉ đọc kho sao lưu và kéo ảnh PostgreSQL, không đụng tham số bí mật.
resource "aws_iam_role" "restore_check" {
  name = "${local.name}-restore-check"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "ec2.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_instance_profile" "restore_check" {
  name = "${local.name}-restore-check"
  role = aws_iam_role.restore_check.name
}

resource "aws_iam_role_policy_attachment" "restore_check_ssm" {
  role       = aws_iam_role.restore_check.name
  policy_arn = "arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore"
}

resource "aws_iam_role_policy" "restore_check" {
  name = "restore-check"
  role = aws_iam_role.restore_check.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect   = "Allow"
        Action   = ["s3:ListBucket", "s3:GetBucketLocation"]
        Resource = local.bucket_arns.backups
      },
      {
        Effect   = "Allow"
        Action   = ["s3:GetObject"]
        Resource = "${local.bucket_arns.backups}/*"
      },
      {
        Effect   = "Allow"
        Action   = ["ecr:GetAuthorizationToken"]
        Resource = "*"
      },
      {
        Effect   = "Allow"
        Action   = ["ecr:BatchGetImage", "ecr:GetDownloadUrlForLayer", "ecr:BatchCheckLayerAvailability"]
        Resource = var.ecr_postgres_arn
      },
      {
        Effect   = "Deny"
        Action   = ["ssm:GetParameter", "ssm:GetParameters", "ssm:GetParametersByPath", "ssm:GetParameterHistory"]
        Resource = "*"
      },
    ]
  })
}
