# Secrets with Vault

Vault holds the real secrets. External Secrets Operator (ESO) copies them into Kubernetes Secrets, which the services already read.

```
Vault --(AppRole login)--> ESO --writes--> Kubernetes Secret --> pods
```

| Vault path | Kubernetes Secret | Keys |
|---|---|---|
| `secret/travel/postgres` | `postgres-credentials` | `username`, `password` |
| `secret/travel/neo4j` | `neo4j-credentials` | same keys as the existing Secret |
| `secret/travel/jwt` | `jwt-keys` | `private-key`, `public-key` (PEM) |
| `secret/travel/first-admin` | `auth-credentials` | `username`, `password` |
| `secret/travel/payment` | `payment-credentials` | `stripe-secret-key`, `paypal-client-id`, `paypal-client-secret` |

Run everything on the server. Replace values in `<...>`.

## 1. Start and unlock Vault

```bash
docker compose -f infra/docker/docker-compose.devops.yml up -d vault
docker exec -it vault sh
export VAULT_ADDR=http://127.0.0.1:8200
vault operator init      # first time only; store the keys and root token safely
vault operator unseal    # three times, with three different keys
vault login              # root token, first setup only
```

## 2. Policies, secrets and users (inside the container)

```bash
sh /vault/bootstrap.sh
vault write auth/userpass/users/<user> password='<strong-password>' policies=admin
vault login -method=userpass username=<user>
vault token revoke <root-token>
exit
```

## 3. Create the JWT key pair

`bootstrap.sh` does not do this, because the Vault image has no `openssl`. Run it on the server.

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out private.pem
openssl pkey -in private.pem -pubout -out public.pem
jq -n --rawfile a private.pem --rawfile b public.pem '{"private-key":$a,"public-key":$b}' |
  docker exec -i -e VAULT_ADDR=http://127.0.0.1:8200 vault vault kv put secret/travel/jwt -
rm private.pem public.pem
```

## 4. Install ESO

```bash
sudo snap install helm --classic
export KUBECONFIG=/etc/rancher/k3s/k3s.yaml
helm repo add external-secrets https://charts.external-secrets.io
helm repo update
helm install external-secrets external-secrets/external-secrets -n external-secrets --create-namespace
kubectl -n external-secrets get pods    # all three 1/1 Running
```

## 5. Give ESO its Vault login

```bash
export V="docker exec -e VAULT_ADDR=http://127.0.0.1:8200 vault vault"
$V write -f -field=secret_id auth/approle/role/travel-eso/secret-id |
  kubectl -n travel create secret generic vault-approle --from-file=secret-id=/dev/stdin
```

This is the only Secret created by hand.

## 6. Apply the sync

```bash
ROLE_ID=$($V read -field=role_id auth/approle/role/travel-eso/role-id)
sed "s/<ROLE_ID>/$ROLE_ID/" infra/k8s/external-secrets/vault-secrets.yaml | kubectl apply -f -
kubectl -n travel get secretstore,externalsecret
```

Expect `Valid` for the store and `SecretSynced` for each secret. `payment-credentials` fails until its Vault path exists.

## 7. Database passwords

Postgres and Neo4j set their password only when their disk is first created. After the first sync, either:

- **Keep the data:** before step 6, put the old passwords into Vault.
- **Reset (this erases all data):**

```bash
kubectl -n travel scale statefulset postgres neo4j --replicas=0
kubectl -n travel delete pvc data-postgres-0 data-neo4j-0 logs-neo4j-0
kubectl -n travel scale statefulset postgres neo4j --replicas=1
kubectl -n travel rollout restart deployment
```

## 8. Check

```bash
kubectl -n travel get pods
```

All pods should be ready. Log in to the app with the `first-admin` values from Vault.

## Adding a new secret

Example: an SMTP password.

1. In the Vault dashboard, create `travel/smtp` with the key `password`.
2. Add this to `vault-secrets.yaml`, then apply it as in step 6:

```yaml
---
apiVersion: external-secrets.io/v1
kind: ExternalSecret
metadata: {name: smtp-credentials, namespace: travel}
spec:
  refreshInterval: 1h
  secretStoreRef: {name: vault, kind: SecretStore}
  target: {name: smtp-credentials}
  dataFrom:
    - extract: {key: travel/smtp}
```

3. Use it in the service's Deployment, under the container's `env`:

```yaml
- name: SMTP_PASSWORD
  valueFrom:
    secretKeyRef: {name: smtp-credentials, key: password}
```

4. Apply the Deployment (or let Jenkins deploy it), after the Secret shows `SecretSynced`.

Paths under `secret/travel/` are already covered by the `travel-read` policy.

## After a server reboot

Vault starts sealed. Unseal it (step 1). Existing Kubernetes Secrets remain, but nothing syncs until then.

## Changing a secret

Edit it in Vault. ESO syncs within 1 hour. Restart the service that uses it. For database passwords, also change the password inside the database.

## Troubleshooting

| Problem | Check |
|---|---|
| `403` on userpass login | `vault auth list` shows `userpass/` |
| Store not `Valid` | `kubectl -n travel describe secretstore vault` |
| Secret not synced | `kubectl -n travel describe externalsecret <name>` |

Never commit the `secret_id`, tokens, unseal keys, `.env` or `.pem` files.