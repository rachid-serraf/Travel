### Run order in the VM
Start Vault: `docker compose -f docker-compose.devops.yml up -d vault`.
Initialize and unseal it (3 of 5 keys), then log in with the root token:
```bash
docker exec -it vault sh
export VAULT_ADDR=http://127.0.0.1:8200
vault operator init
vault operator unseal      # three times
vault login
```
Still inside the container, run sh /vault/bootstrap.sh.
Create your login user and attach the narrow policy:
```bash
vault auth enable userpass
vault write auth/userpass/users/<your-user> password='<strong-password>' policies=admin
```
Log in as that user, check that vault kv get secret/travel/postgres works, then revoke the root token: vault token revoke <root-token>.
## Auth secrets

`bootstrap.sh` seeds two secrets used by `auth-service`:

- `secret/travel/first-admin` (`username`, `password`, optional `email`) -> inject as `FIRST_ADMIN_USERNAME`, `FIRST_ADMIN_PASSWORD`, and `FIRST_ADMIN_EMAIL`; the first admin is created at startup when the account does not exist yet.
- `secret/travel/jwt` (`private-key-base64`, `public-key-base64`) -> inject as `JWT_PRIVATE_KEY` and `JWT_PUBLIC_KEY` for stable RS256 signing across restarts. If no key is injected, the service generates an ephemeral development key pair.
