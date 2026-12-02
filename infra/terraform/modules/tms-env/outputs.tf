output "instance_id" {
  value = aws_instance.app.id
}

output "volume_id" {
  value = aws_instance.app.root_block_device[0].volume_id
}

output "elastic_ip" {
  value = aws_eip.app.public_ip
}

output "deploy_role_arn" {
  description = "Đặt vào secret GitHub AWS_STAGING_DEPLOY_ROLE_ARN hoặc AWS_PROD_DEPLOY_ROLE_ARN"
  value       = aws_iam_role.deploy.arn
}

output "buckets" {
  value = local.buckets
}

output "instance_role_arn" {
  value = aws_iam_role.instance.arn
}
