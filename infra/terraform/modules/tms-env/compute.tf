data "aws_ssm_parameter" "al2023_arm64" {
  name = "/aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-arm64"
}

resource "aws_instance" "app" {
  ami                    = data.aws_ssm_parameter.al2023_arm64.insecure_value
  instance_type          = var.instance_type
  subnet_id              = aws_subnet.public.id
  vpc_security_group_ids = [aws_security_group.app.id]
  iam_instance_profile   = aws_iam_instance_profile.instance.name

  # Không key_name, không user_data: vào máy bằng Session Manager, cấu hình bằng bootstrap.sh qua SSM.
  # IP công khai duy nhất là Elastic IP bên dưới (subnet không tự cấp IP).
  disable_api_termination = local.is_prod

  metadata_options {
    http_endpoint = "enabled"
    http_tokens   = "required"
    # Container gọi S3, CloudWatch bằng quyền vai trò máy: cần thêm một bước mạng tới IMDS.
    http_put_response_hop_limit = 2
  }

  root_block_device {
    volume_type           = "gp3"
    volume_size           = 60
    encrypted             = true
    delete_on_termination = !local.is_prod
    tags                  = { Name = local.name, env = var.env }
  }

  tags = { Name = local.name, env = var.env }

  lifecycle {
    # AMI "mới nhất" đổi theo thời gian; không được để apply thay máy (mất ổ chứa cơ sở dữ liệu).
    ignore_changes = [ami]
  }
}

resource "aws_eip" "app" {
  domain   = "vpc"
  instance = aws_instance.app.id

  tags = { Name = local.name }

  depends_on = [aws_internet_gateway.this]
}
