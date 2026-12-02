# GitHub Actions xác thực với AWS bằng OIDC, không lưu khoá AWS trong GitHub (tab 8 § Quy trình CI/CD).
# Vai trò triển khai nằm ở modules/tms-env vì quyền của chúng gắn với máy và bucket của từng môi trường.
resource "aws_iam_openid_connect_provider" "github" {
  url            = "https://token.actions.githubusercontent.com"
  client_id_list = ["sts.amazonaws.com"]
}
