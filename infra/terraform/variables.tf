variable "atlas_org_id" {
  description = "MongoDB Atlas organization id where the project will be created."
  type        = string
}

variable "project_name" {
  description = "Name of the Atlas project."
  type        = string
  default     = "franchises-api"
}

variable "cluster_name" {
  description = "Name of the Atlas cluster."
  type        = string
  default     = "franchises-cluster"
}

variable "cloud_provider" {
  description = "Cloud provider backing the cluster (AWS, GCP or AZURE)."
  type        = string
  default     = "AWS"
}

variable "region" {
  description = "Atlas region name, e.g. US_EAST_1."
  type        = string
  default     = "US_EAST_1"
}

variable "instance_size" {
  description = "Cluster tier. M0 is the free tier."
  type        = string
  default     = "M0"
}

variable "database_name" {
  description = "Database used by the application."
  type        = string
  default     = "franchises_db"
}

variable "db_username" {
  description = "Database user for the application."
  type        = string
  default     = "franchises_app"
}

variable "db_password" {
  description = "Password of the database user."
  type        = string
  sensitive   = true
}

variable "allowed_cidrs" {
  description = "CIDR blocks allowed to connect to the cluster. Restrict it outside of demos."
  type        = list(string)
  default     = ["0.0.0.0/0"]
}
