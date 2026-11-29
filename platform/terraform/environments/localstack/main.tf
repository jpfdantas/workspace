terraform {
  required_version = ">= 1.10.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.80"
    }
  }
}

provider "aws" {
  region                      = "us-east-1"
  access_key                  = "test"
  secret_key                  = "test"
  skip_credentials_validation = true
  skip_metadata_api_check     = true
  skip_requesting_account_id  = true

  endpoints {
    ec2 = "http://localhost:4566"
    eks = "http://localhost:4566"
    iam = "http://localhost:4566"
    kms = "http://localhost:4566"
    rds = "http://localhost:4566"
  }
}

module "vpc" {
  source = "../../modules/vpc"
  name   = "people-platform-local"
}

module "kubernetes" {
  source       = "../../modules/kubernetes"
  cluster_name = "people-platform-local"
  vpc_id       = module.vpc.vpc_id
  subnet_ids   = module.vpc.private_subnet_ids
}

module "people_db" {
  source     = "../../modules/database"
  identifier = "people-local-db"
  db_name    = "people_db"
  username   = "postgres"
  password   = var.db_password
}

module "contact_points_db" {
  source     = "../../modules/database"
  identifier = "contact-points-local-db"
  db_name    = "contact_points_db"
  username   = "postgres"
  password   = var.db_password
}

variable "db_password" {
  type      = string
  sensitive = true
  default   = "local-terraform-placeholder"
}
