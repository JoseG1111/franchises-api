output "project_id" {
  description = "Atlas project id."
  value       = mongodbatlas_project.this.id
}

output "connection_string_srv" {
  description = "SRV connection string without credentials."
  value       = mongodbatlas_advanced_cluster.this.connection_strings[0].standard_srv
}

output "mongodb_uri" {
  description = "Full MONGODB_URI for the application."
  sensitive   = true

  value = format(
    "mongodb+srv://%s:%s@%s/%s?retryWrites=true&w=majority",
    var.db_username,
    urlencode(var.db_password),
    trimprefix(mongodbatlas_advanced_cluster.this.connection_strings[0].standard_srv, "mongodb+srv://"),
    var.database_name,
  )
}
