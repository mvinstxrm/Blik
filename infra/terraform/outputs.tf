output "vpc_id" {
  value = module.vpc.vpc_id
}

output "s3_media_bucket" {
  value = aws_s3_bucket.media.bucket
}

output "postgres_endpoint" {
  value = aws_db_instance.postgres.endpoint
}

output "redis_primary_endpoint" {
  value = aws_elasticache_replication_group.redis.primary_endpoint_address
}

output "eks_cluster_name" {
  value = module.eks.cluster_name
}

output "alb_dns_name" {
  value = aws_lb.api.dns_name
}
