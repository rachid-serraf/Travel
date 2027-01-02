#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT_DIR"

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

log() {
    printf '\n[infra-test] %s\n' "$*"
}

require_tool() {
    if ! command -v "$1" >/dev/null 2>&1; then
        echo "ERROR: required tool '$1' is not installed" >&2
        exit 1
    fi
}

test_k8s() {
    require_tool kubeconform
    log "Validating Kubernetes manifests"
    kubeconform -strict -summary -ignore-missing-schemas infra/k8s
}

test_ansible() {
    require_tool ansible-playbook
    local playbooks=(
        infra/ansible/deploy.yml
        infra/ansible/provision-worker.yml
        infra/ansible/retire-host-worker.yml
    )
    for playbook in "${playbooks[@]}"; do
        log "Syntax-checking Ansible playbook: ${playbook}"
        ansible-playbook --syntax-check -i infra/ansible/inventory.ini.example "$playbook"
    done
}

test_vault() {
    require_tool vault
    require_tool sh
    require_tool timeout

    for policy in infra/docker/vault/policies/*.hcl; do
        log "Validating Vault policy syntax: ${policy}"
        cp "$policy" "$TMP_DIR/policy.hcl"
        vault policy fmt "$TMP_DIR/policy.hcl" >/dev/null
    done

    log "Validating Vault bootstrap script syntax"
    sh -n infra/docker/vault/bootstrap.sh

    log "Validating Vault ExternalSecret paths are covered by travel-read policy"
    if ! grep -qE 'path[[:space:]]+"secret/data/travel/\*"' \
        infra/docker/vault/policies/travel-read.hcl; then
        echo "ERROR: travel-read policy does not grant secret/data/travel/*" >&2
        exit 1
    fi
    while IFS= read -r key; do
        [ -n "$key" ] || continue
        case "$key" in
            travel/*)
                echo "OK: secret/data/${key} is covered by the travel-read policy"
                ;;
            *)
                echo "ERROR: ExternalSecret key '${key}' is outside secret/data/travel/*" >&2
                exit 1
                ;;
        esac
    done < <(grep -E 'extract:.*key:' infra/k8s/external-secrets/vault-secrets.yaml \
        | sed -E 's/.*key:[[:space:]]*([^}[:space:]]+).*/\1/')

    log "Validating Vault server config parses and starts"
    mkdir -p "$TMP_DIR/data"
    awk -v data_dir="$TMP_DIR/data" '
        /^[[:space:]]*path[[:space:]]*=/ { print "  path = \"" data_dir "\""; next }
        /^[[:space:]]*address[[:space:]]*=/ { print "  address = \"127.0.0.1:0\""; next }
        { print }
    ' infra/docker/vault/config.hcl > "$TMP_DIR/config.hcl"

    local rc=0
    set +e
    timeout 5 vault server -config="$TMP_DIR/config.hcl" > "$TMP_DIR/vault.log" 2>&1
    rc=$?
    set -e
    if ! grep -q 'Vault server started' "$TMP_DIR/vault.log"; then
        cat "$TMP_DIR/vault.log" >&2
        echo "ERROR: Vault failed to start with infra/docker/vault/config.hcl" >&2
        exit 1
    fi
    if [ "$rc" -ne 124 ]; then
        echo "ERROR: Vault server exited unexpectedly with status ${rc}" >&2
        cat "$TMP_DIR/vault.log" >&2
        exit 1
    fi
    echo "OK: Vault server config parsed and started"
}

case "${1:-all}" in
    k8s)
        test_k8s
        ;;
    ansible)
        test_ansible
        ;;
    vault)
        test_vault
        ;;
    all)
        test_k8s
        test_ansible
        test_vault
        ;;
    *)
        echo "Usage: $0 [all|k8s|ansible|vault]" >&2
        exit 2
        ;;
esac
