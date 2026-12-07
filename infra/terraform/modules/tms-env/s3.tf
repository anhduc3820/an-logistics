# Ba bucket theo tab 8 § Tài nguyên AWS.

# --- proofs: ảnh bằng chứng, riêng tư
resource "aws_s3_bucket" "proofs" {
  bucket = local.buckets.proofs
}

resource "aws_s3_bucket_public_access_block" "proofs" {
  bucket                  = aws_s3_bucket.proofs.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_versioning" "proofs" {
  bucket = aws_s3_bucket.proofs.id

  versioning_configuration {
    status = "Enabled"
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "proofs" {
  bucket = aws_s3_bucket.proofs.id

  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

resource "aws_s3_bucket_lifecycle_configuration" "proofs" {
  bucket     = aws_s3_bucket.proofs.id
  depends_on = [aws_s3_bucket_versioning.proofs]

  rule {
    id     = "tiering"
    status = "Enabled"

    filter {}

    transition {
      days          = 90
      storage_class = "STANDARD_IA"
    }

    noncurrent_version_expiration {
      noncurrent_days = 30
    }

    expiration {
      expired_object_delete_marker = true
    }

    abort_incomplete_multipart_upload {
      days_after_initiation = 7
    }
  }

  # File xuất Excel/PDF (ORD-05, RPT-01, RPT-03) dùng chung bucket proofs, prefix exports/: tự xoá sau 7 ngày
  # (tab 8, Đ-09, quyết định điểm chặn P08-T06). Bản cũ của đối tượng bị xoá cũng không giữ lại.
  rule {
    id     = "expire-exports"
    status = "Enabled"

    filter {
      prefix = "exports/"
    }

    expiration {
      days = 7
    }

    noncurrent_version_expiration {
      noncurrent_days = 1
    }
  }
}

# Ứng dụng tài xế PUT ảnh thẳng lên S3 bằng URL ký sẵn (tab 5), nên trình duyệt cần CORS.
resource "aws_s3_bucket_cors_configuration" "proofs" {
  bucket = aws_s3_bucket.proofs.id

  cors_rule {
    allowed_origins = ["https://${var.domain_name}"]
    allowed_methods = ["GET", "PUT"]
    allowed_headers = ["*"]
    expose_headers  = ["ETag"]
    max_age_seconds = 3000
  }
}

# --- static: bản đồ nền (basemap/ công khai) và gói phát hành (releases/, riêng tư)
resource "aws_s3_bucket" "static" {
  bucket = local.buckets.static
}

resource "aws_s3_bucket_public_access_block" "static" {
  bucket            = aws_s3_bucket.static.id
  block_public_acls = true
  # Riêng bucket này phải cho phép chính sách công khai, giới hạn ở basemap/ (tab 8).
  block_public_policy     = false
  ignore_public_acls      = true
  restrict_public_buckets = false
}

resource "aws_s3_bucket_server_side_encryption_configuration" "static" {
  bucket = aws_s3_bucket.static.id

  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

resource "aws_s3_bucket_policy" "static" {
  bucket     = aws_s3_bucket.static.id
  depends_on = [aws_s3_bucket_public_access_block.static]

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid       = "PublicBasemap"
      Effect    = "Allow"
      Principal = "*"
      Action    = "s3:GetObject"
      Resource  = "${local.bucket_arns.static}/basemap/*"
    }]
  })
}

resource "aws_s3_bucket_cors_configuration" "static" {
  bucket = aws_s3_bucket.static.id

  cors_rule {
    allowed_origins = ["https://${var.domain_name}"]
    allowed_methods = ["GET", "HEAD"]
    allowed_headers = ["Range", "If-Match"]
    expose_headers  = ["ETag", "Content-Length", "Content-Range", "Accept-Ranges"]
    max_age_seconds = 3000
  }
}

# --- backups: kho pgBackRest
resource "aws_s3_bucket" "backups" {
  bucket = local.buckets.backups
}

resource "aws_s3_bucket_public_access_block" "backups" {
  bucket                  = aws_s3_bucket.backups.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_versioning" "backups" {
  bucket = aws_s3_bucket.backups.id

  versioning_configuration {
    status = "Enabled"
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "backups" {
  bucket = aws_s3_bucket.backups.id

  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

# pgBackRest xoá bản hết hạn (tạo delete marker); phiên bản cũ còn 30 ngày để cứu khi xoá nhầm.
resource "aws_s3_bucket_lifecycle_configuration" "backups" {
  bucket     = aws_s3_bucket.backups.id
  depends_on = [aws_s3_bucket_versioning.backups]

  rule {
    id     = "expire-old-versions"
    status = "Enabled"

    filter {}

    noncurrent_version_expiration {
      noncurrent_days = 30
    }

    expiration {
      expired_object_delete_marker = true
    }

    abort_incomplete_multipart_upload {
      days_after_initiation = 7
    }
  }
}

# "Người dùng IAM thường không có quyền xoá" (tab 8). Vai trò máy vẫn xoá được vì pgBackRest cần dọn.
resource "aws_s3_bucket_policy" "backups" {
  bucket     = aws_s3_bucket.backups.id
  depends_on = [aws_s3_bucket_public_access_block.backups]

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid       = "NoDeleteByIamUsers"
      Effect    = "Deny"
      Principal = "*"
      Action    = ["s3:DeleteObject", "s3:DeleteObjectVersion"]
      Resource  = "${local.bucket_arns.backups}/*"
      Condition = { StringEquals = { "aws:PrincipalType" = "User" } }
    }]
  })
}
