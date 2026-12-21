# Secrets
path "secret/*" {
  capabilities = ["create", "read", "update", "delete", "list"]
}

# Policies
path "sys/policies/acl/*" {
  capabilities = ["create", "read", "update", "delete", "list"]
}

# Auth methods
path "auth/*" {
  capabilities = ["create", "read", "update", "delete", "list"]
}
path "sys/auth*" {
  capabilities = ["create", "read", "update", "delete", "list", "sudo"]
}

# Secret engine mounts
path "sys/mounts*" {
  capabilities = ["create", "read", "update", "delete", "list"]
}

# Audit devices (enabling one needs sudo)
path "sys/audit*" {
  capabilities = ["create", "read", "update", "delete", "list", "sudo"]
}

# Health checks
path "sys/health" {
  capabilities = ["read"]
}