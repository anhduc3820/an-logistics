data "aws_caller_identity" "current" {}

locals {
  is_prod = var.env == "prod"
  name    = "tms-${var.env}"
  account = data.aws_caller_identity.current.account_id

  buckets = {
    proofs  = "${var.bucket_prefix}-${var.env}-proofs"
    static  = "${var.bucket_prefix}-${var.env}-static"
    backups = "${var.bucket_prefix}-${var.env}-backups"
  }
  bucket_arns = { for k, name in local.buckets : k => "arn:aws:s3:::${name}" }

  parameter_arns = [
    "arn:aws:ssm:${var.region}:${local.account}:parameter/tms/${var.env}",
    "arn:aws:ssm:${var.region}:${local.account}:parameter/tms/${var.env}/*",
  ]
}
