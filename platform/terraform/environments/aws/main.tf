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
  region = var.aws_region
}

variable "aws_region" {
  type    = string
  default = "sa-east-1"
}

variable "db_password" {
  type      = string
  sensitive = true
}

module "vpc" {
  source = "../../modules/vpc"
  name   = "people-platform-prod"
}

module "kubernetes" {
  source       = "../../modules/kubernetes"
  cluster_name = "people-platform-prod"
  vpc_id       = module.vpc.vpc_id
  subnet_ids   = module.vpc.private_subnet_ids
}

module "people_db" {
  source     = "../../modules/database"
  identifier = "people-prod-db"
  db_name    = "people_db"
  username   = "people_admin"
  password   = var.db_password
}

module "contact_points_db" {
  source     = "../../modules/database"
  identifier = "contact-points-prod-db"
  db_name    = "contact_points_db"
  username   = "contacts_admin"
  password   = var.db_password
}
