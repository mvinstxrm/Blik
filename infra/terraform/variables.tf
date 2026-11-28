variable "aws_region" {
  type        = string
  default     = "eu-central-1"
  description = "Primary AWS deployment region"
}

variable "environment" {
  type        = string
  default     = "staging"
  description = "Deployment environment (staging | prod)"
}

variable "vpc_cidr" {
  type        = string
  default     = "10.42.0.0/16"
}

variable "db_instance_class" {
  type        = string
  default     = "db.t4g.medium"
}

variable "redis_node_type" {
  type        = string
  default     = "cache.t4g.micro"
}
