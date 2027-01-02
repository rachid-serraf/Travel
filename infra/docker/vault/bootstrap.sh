#!/bin/sh
# Idempotent Vault bootstrap. Run inside the vault container, after login.
set -eu

export VAULT_ADDR="${VAULT_ADDR:-http://127.0.0.1:8200}"

echo "==> KV v2 engine"
vault secrets list | grep -q '^secret/' || vault secrets enable -path=secret kv-v2

echo "==> Policies"
vault policy write admin       /vault/policies/admin.hcl
vault policy write travel-read /vault/policies/travel-read.hcl

echo "==> Audit log"
vault audit list 2>/dev/null | grep -q '^file/' || \
  vault audit enable file file_path=/vault/logs/audit.log

echo "==> Userpass (human logins)"
vault auth list | grep -q '^userpass/' || vault auth enable userpass

echo "==> AppRole"
vault auth list | grep -q '^approle/' || vault auth enable approle
vault write auth/approle/role/travel-eso \
  token_policies=travel-read token_ttl=1h token_max_ttl=4h

echo "==> Seed secrets (only if missing)"
rand() { head -c "$1" /dev/urandom | base64 | tr -d '\n'; }

vault kv get secret/travel/postgres >/dev/null 2>&1 || \
  vault kv put secret/travel/postgres username=travel password="$(rand 24)"
vault kv get secret/travel/neo4j >/dev/null 2>&1 || \
  vault kv put secret/travel/neo4j username=neo4j password="$(rand 24)"
vault kv get secret/travel/first-admin >/dev/null 2>&1 || \
  vault kv put secret/travel/first-admin username=admin password="$(rand 24)" >/dev/null

# The Vault image has no openssl, so the JWT key pair is created on the host
if ! vault kv get -field=private-key secret/travel/jwt >/dev/null 2>&1; then
  echo "!! secret/travel/jwt has no private-key. Create the key pair on the host: docs/VAULT.md, step 3"
fi

echo "==> Done. AppRole role_id:"
vault read -field=role_id auth/approle/role/travel-eso/role-id
echo "Generate a secret_id yourself with:"
echo "  vault write -f auth/approle/role/travel-eso/secret-id"