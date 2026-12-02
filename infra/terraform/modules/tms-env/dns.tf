resource "aws_route53_record" "app" {
  zone_id = var.zone_id
  name    = var.domain_name
  type    = "A"
  ttl     = 300
  records = [aws_eip.app.public_ip]
}

# Chỉ prod: staging tắt ban đêm nên health check sẽ báo động giả.
resource "aws_route53_health_check" "app" {
  count = local.is_prod ? 1 : 0

  fqdn              = var.domain_name
  type              = "HTTPS"
  port              = 443
  resource_path     = "/actuator/health"
  request_interval  = 30
  failure_threshold = 2
  enable_sni        = true

  tags = { Name = local.name }
}
