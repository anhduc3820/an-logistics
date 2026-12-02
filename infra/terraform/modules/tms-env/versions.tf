terraform {
  required_version = "~> 1.17"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.74.0"
      # us-east-1: số đo health check của Route 53 chỉ có ở đó
      configuration_aliases = [aws.use1]
    }
  }
}
