terraform {
  required_version = ">= 1.7.0"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.60"
    }
  }
  # TODO: Configure remote S3 + DynamoDB state backend before production apply.
  # backend "s3" {
  #   bucket         = "blik-terraform-state"
  #   key            = "prod/terraform.tfstate"
  #   region         = "eu-central-1"
  #   dynamodb_table = "blik-terraform-locks"
  #   encrypt        = true
  # }
}

provider "aws" {
  region = var.aws_region
  default_tags {
    tags = {
      Project     = "blik"
      Environment = var.environment
      ManagedBy   = "terraform"
    }
  }
}

# 1. VPC & Networking
module "vpc" {
  source  = "terraform-aws-modules/vpc/aws"
  version = "~> 5.13"

  name = "blik-${var.environment}-vpc"
  cidr = var.vpc_cidr

  azs             = ["${var.aws_region}a", "${var.aws_region}b", "${var.aws_region}c"]
  private_subnets = ["10.42.1.0/24", "10.42.2.0/24", "10.42.3.0/24"]
  public_subnets  = ["10.42.101.0/24", "10.42.102.0/24", "10.42.103.0/24"]

  enable_nat_gateway   = true
  single_nat_gateway   = var.environment != "prod"
  enable_dns_hostnames = true
}

# 2. Encrypted S3 Media Bucket (zero-plaintext E2EE blobs)
resource "aws_s3_bucket" "media" {
  bucket = "blik-${var.environment}-encrypted-media"
}

resource "aws_s3_bucket_server_side_encryption_configuration" "media" {
  bucket = aws_s3_bucket.media.id
  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

resource "aws_s3_bucket_public_access_block" "media" {
  bucket                  = aws_s3_bucket.media.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

# 3. RDS PostgreSQL 16 (Encrypted + Automated 30-day Backups)
resource "aws_db_subnet_group" "blik" {
  name       = "blik-${var.environment}-db-subnets"
  subnet_ids = module.vpc.private_subnets
}

resource "aws_db_instance" "postgres" {
  identifier              = "blik-${var.environment}-pg16"
  engine                  = "postgres"
  engine_version          = "16.4"
  instance_class          = var.db_instance_class
  allocated_storage       = 50
  max_allocated_storage   = 500
  storage_encrypted       = true
  db_name                 = "blik"
  username                = "blik"
  manage_master_user_password = true
  db_subnet_group_name    = aws_db_subnet_group.blik.name
  backup_retention_period = 30
  multi_az                = var.environment == "prod"
  skip_final_snapshot     = var.environment != "prod"
}

# 4. ElastiCache Redis 7 (Presence, Typing, Rate Limits)
resource "aws_elasticache_subnet_group" "blik" {
  name       = "blik-${var.environment}-redis-subnets"
  subnet_ids = module.vpc.private_subnets
}

resource "aws_elasticache_replication_group" "redis" {
  replication_group_id       = "blik-${var.environment}-redis"
  description                = "Blik presence & rate-limit cache"
  engine                     = "redis"
  engine_version             = "7.1"
  node_type                  = var.redis_node_type
  num_cache_clusters         = var.environment == "prod" ? 2 : 1
  at_rest_encryption_enabled = true
  transit_encryption_enabled = true
  subnet_group_name          = aws_elasticache_subnet_group.blik.name
}

# 5. EKS Cluster for blik-server + dedicated LiveKit/coturn nodes
module "eks" {
  source  = "terraform-aws-modules/eks/aws"
  version = "~> 20.24"

  cluster_name    = "blik-${var.environment}-eks"
  cluster_version = "1.31"
  vpc_id          = module.vpc.vpc_id
  subnet_ids      = module.vpc.private_subnets

  eks_managed_node_groups = {
    api_core = {
      min_size       = 2
      max_size       = 10
      desired_size   = 2
      instance_types = ["t3.medium"]
    }
    rtc_media = {
      # TODO: Assign Elastic IPs and open UDP 7882 & 3478/5349 in security group for LiveKit + coturn
      min_size       = 1
      max_size       = 6
      desired_size   = 1
      instance_types = ["c6i.large"]
      labels         = { role = "rtc" }
    }
  }
}

# 6. Application Load Balancer (TLS 1.3 termination + WebSocket upgrade)
resource "aws_lb" "api" {
  name               = "blik-${var.environment}-alb"
  internal           = false
  load_balancer_type = "application"
  subnets            = module.vpc.public_subnets
  # TODO: Attach security_groups & ACM TLS certificate listener for api.blik.app
}
