# Snapshot ổ đĩa 01:00 giờ Việt Nam, giữ 14 bản (tab 8 § Sao lưu). DLM tính giờ UTC.
# Snapshot trước mỗi lần triển khai do deploy-prod.yml tạo và tự dọn: DLM chỉ dọn bản do chính nó tạo.
resource "aws_iam_role" "dlm" {
  name = "${local.name}-dlm"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "dlm.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role_policy_attachment" "dlm" {
  role       = aws_iam_role.dlm.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AWSDataLifecycleManagerServiceRole"
}

resource "aws_dlm_lifecycle_policy" "daily" {
  description        = "Daily EBS snapshot of ${local.name} keep 14"
  execution_role_arn = aws_iam_role.dlm.arn
  state              = "ENABLED"

  # Chờ gắn quyền xong, nếu không DLM từ chối vai trò ở lần apply đầu.
  depends_on = [aws_iam_role_policy_attachment.dlm]

  policy_details {
    resource_types = ["VOLUME"]
    target_tags    = { env = var.env }

    schedule {
      name      = "daily"
      copy_tags = true

      create_rule {
        interval      = 24
        interval_unit = "HOURS"
        times         = ["18:00"]
      }

      retain_rule {
        count = 14
      }

      tags_to_add = { Snapshot = "daily" }
    }
  }
}
