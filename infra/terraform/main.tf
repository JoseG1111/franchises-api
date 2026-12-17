resource "mongodbatlas_project" "this" {
  name   = var.project_name
  org_id = var.atlas_org_id
}

resource "mongodbatlas_advanced_cluster" "this" {
  project_id   = mongodbatlas_project.this.id
  name         = var.cluster_name
  cluster_type = "REPLICASET"

  replication_specs {
    region_configs {
      # Shared tiers (M0/M2/M5) use the TENANT provider backed by a real cloud provider.
      provider_name         = var.instance_size == "M0" ? "TENANT" : var.cloud_provider
      backing_provider_name = var.instance_size == "M0" ? var.cloud_provider : null
      region_name           = var.region
      priority              = 7

      electable_specs {
        instance_size = var.instance_size
        node_count    = var.instance_size == "M0" ? null : 3
      }
    }
  }
}

resource "mongodbatlas_database_user" "app" {
  project_id         = mongodbatlas_project.this.id
  username           = var.db_username
  password           = var.db_password
  auth_database_name = "admin"

  roles {
    role_name     = "readWrite"
    database_name = var.database_name
  }

  scopes {
    name = mongodbatlas_advanced_cluster.this.name
    type = "CLUSTER"
  }
}

resource "mongodbatlas_project_ip_access_list" "this" {
  for_each = toset(var.allowed_cidrs)

  project_id = mongodbatlas_project.this.id
  cidr_block = each.value
  comment    = "Managed by Terraform"
}
