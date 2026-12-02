# tms-app: tag là mã commit nên không được ghi đè, giữ 20 ảnh (tab 8 § Tài nguyên AWS).
resource "aws_ecr_repository" "app" {
  name                 = "tms-app"
  image_tag_mutability = "IMMUTABLE"

  image_scanning_configuration {
    scan_on_push = true
  }

  encryption_configuration {
    encryption_type = "AES256"
  }
}

resource "aws_ecr_lifecycle_policy" "app" {
  repository = aws_ecr_repository.app.name
  policy = jsonencode({
    rules = [{
      rulePriority = 1
      description  = "Keep the 20 most recent images"
      selection = {
        tagStatus   = "any"
        countType   = "imageCountMoreThan"
        countNumber = 20
      }
      action = { type = "expire" }
    }]
  })
}

# tms-postgres: PostGIS + pgBackRest; tag 18-3.6-<mã băm infra/postgres>. Giữ 10 để prod đi chậm vẫn còn ảnh.
resource "aws_ecr_repository" "postgres" {
  name                 = "tms-postgres"
  image_tag_mutability = "IMMUTABLE"

  image_scanning_configuration {
    scan_on_push = true
  }

  encryption_configuration {
    encryption_type = "AES256"
  }
}

resource "aws_ecr_lifecycle_policy" "postgres" {
  repository = aws_ecr_repository.postgres.name
  policy = jsonencode({
    rules = [{
      rulePriority = 1
      description  = "Keep the 10 most recent images"
      selection = {
        tagStatus   = "any"
        countType   = "imageCountMoreThan"
        countNumber = 10
      }
      action = { type = "expire" }
    }]
  })
}
