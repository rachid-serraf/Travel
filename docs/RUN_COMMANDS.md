# Run Commands

Commands for running every service and each service separately. Run from the repository root unless noted.

## Local infrastructure (PostgreSQL + Neo4j)

```sh
cp .env.example .env                  # once, then edit credentials
docker compose up -d postgres neo4j   # both
docker compose up -d postgres         # PostgreSQL only
docker compose up -d neo4j            # Neo4j only
docker compose ps
docker compose logs -f postgres
docker compose logs -f neo4j
docker compose down                   # stop
docker compose down -v                # stop + delete data volumes
```

PostgreSQL: `127.0.0.1:5432`. Neo4j: `127.0.0.1:7474` (HTTP), `127.0.0.1:7687` (Bolt).

## Spring Boot services (separately)

`gradle` is not installed; use `services/gradlew`. Run each in its own terminal from `services/`:

```sh
cd services
./gradlew :api-gateway:bootRun       # port 8080
./gradlew :auth-service:bootRun      # port 8081
./gradlew :user-service:bootRun      # port 8082
./gradlew :travel-service:bootRun    # port 8083
./gradlew :payment-service:bootRun   # port 8084
```

Run a single service on another port:

```sh
SERVER_PORT=8090 ./gradlew :user-service:bootRun
```

Each `application.yml` imports `.env` automatically, so no shell exports are needed.

## All Spring Boot services at once

Option A - background jobs:

```sh
cd services
./gradlew :api-gateway:bootRun     > /tmp/api-gateway.log 2>&1 &
./gradlew :auth-service:bootRun    > /tmp/auth-service.log 2>&1 &
./gradlew :user-service:bootRun    > /tmp/user-service.log 2>&1 &
./gradlew :travel-service:bootRun  > /tmp/travel-service.log 2>&1 &
./gradlew :payment-service:bootRun > /tmp/payment-service.log 2>&1 &
wait
```

Stop them with `kill $(jobs -p)`.

Option B - one Gradle call:

```sh
cd services
./gradlew :api-gateway:bootRun :auth-service:bootRun :user-service:bootRun :travel-service:bootRun :payment-service:bootRun --parallel
```

## Gradle dev helper (`services/dev.gradle`)

Run from `services/`. Start local infrastructure first (`docker compose up -d postgres neo4j`).

```sh
cd services
./gradlew dev                              # start all services
./gradlew dev up                           # same as above
./gradlew dev start api-gateway            # start one service
./gradlew dev status                       # show PID + alive status
./gradlew dev down                         # stop all services
./gradlew dev down api-gateway             # stop one service
./gradlew dev stop auth-service            # same as down
./gradlew dev restart                      # restart all services
./gradlew dev restart auth-service         # restart one service
./gradlew dev restart auth-service user-service
./gradlew dev compile                      # compile all services
./gradlew dev compile api-gateway          # compile one service
```

- Subcommands: `up`, `start`, `down`, `stop`, `restart`, `status`, `compile`.
- Service names: `api-gateway`, `auth-service`, `user-service`, `travel-service`, `payment-service`.
- Logs are written to `services/.dev/<service>.log`.
- PIDs are tracked in `services/.dev/pids`; do not edit or commit `.dev/`.

## Authentication quick check

```sh
# Login through the gateway (default first admin from .env)
curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"local-admin-password"}'

# Public JWKS
curl http://localhost:8080/.well-known/jwks.json

# Protected endpoint: 401 without a token, 403 for non-admin roles
curl -i http://localhost:8080/api/users
```

## Build, test, and images

```sh
cd services
./gradlew test
./gradlew clean build
./gradlew :user-service:build
./gradlew :user-service:jibDockerBuild
./gradlew :api-gateway:jibDockerBuild
./gradlew :auth-service:jibDockerBuild
./gradlew :travel-service:jibDockerBuild
./gradlew :payment-service:jibDockerBuild
```

## Infrastructure validation

Jenkins runs the `Infrastructure Tests` stage when files under `infra/` (or the Jenkinsfile) change. Run the same checks locally with `kubeconform`, `ansible-playbook`, and `vault` installed:

```sh
bash infra/tests/run.sh all     # k8s + ansible + vault
bash infra/tests/run.sh k8s     # kubeconform schema validation
bash infra/tests/run.sh ansible # ansible-playbook --syntax-check
bash infra/tests/run.sh vault   # policies, config, bootstrap script, ESO paths
```

## Kubernetes deployment (k3s)

Full deployment walkthrough (build/push, secrets, ingress, verification, troubleshooting): [DEPLOYMENT.md](DEPLOYMENT.md).

Manifests live in `infra/k8s/`. `infra/ansible/deploy.yml` targets the `cloud` inventory group (`devops-lab`), replaces `travel/<service>:local` with `ghcr.io/rachid-serraf/travel-<service>:<image_tag>`, and waits for each rollout. If a rollout fails it runs `kubectl rollout undo` (only works when a previous revision exists).

### Build and push images

`k3s-worker` is `linux/amd64`, so the image manifest must include `linux/amd64`.

Frontend (Angular built with nginx; Dockerfile builds Node natively via `$BUILDPLATFORM`):

```sh
docker buildx build --platform linux/amd64 \
  -t ghcr.io/rachid-serraf/travel-frontend:v1 \
  --push frontend
```

On the arm64 `devops-lab` host, enable amd64 emulation once if needed:

```sh
docker run --privileged --rm tonistiigi/binfmt --install amd64
```

For both architectures:

```sh
docker buildx build --platform linux/amd64,linux/arm64 \
  -t ghcr.io/rachid-serraf/travel-frontend:v1 \
  --push frontend
```

Backend services build a local image with Jib; tag and push it for the tag used in the deploy:

```sh
cd services
./gradlew :user-service:jibDockerBuild
docker tag travel/user-service:local ghcr.io/rachid-serraf/travel-user-service:v1
docker push ghcr.io/rachid-serraf/travel-user-service:v1
```

### Deploy

Run from the repo root or `infra/ansible`:

```sh
ansible-playbook -i infra/ansible/inventory.ini infra/ansible/deploy.yml \
  -e '{"image_tag":"v1","services":["user-service","frontend"]}'
```

`image_tag` and `services` are required. `services` must match the manifest filenames in `infra/k8s/`.

Apply the Ingress separately (it is not a Deployment/service rollout):

```sh
kubectl apply -f infra/k8s/travel-ingress.yaml
```

It uses the cluster's `nginx` IngressClass and routes `/api` and `/.well-known` to `api-gateway:8080`, everything else to `frontend:80`.

### GHCR pull access

If a package is public, no secret is needed. If private, create a pull secret and attach it to the namespace default ServiceAccount:

```sh
kubectl -n travel create secret docker-registry ghcr-pull \
  --docker-server=ghcr.io \
  --docker-username=rachid-serraf \
  --docker-password=<YOUR_GHCR_PAT>

kubectl -n travel patch serviceaccount default \
  -p '{"imagePullSecrets":[{"name":"ghcr-pull"}]}'
```

If a public package previously had a broken secret reference, remove it:

```sh
kubectl -n travel patch serviceaccount default --type=json \
  -p='[{"op":"remove","path":"/imagePullSecrets"}]'
```

### Application secrets

`auth-service` reads optional secrets `auth-credentials` (keys `username`, `password`) and `jwt-keys` (keys `private-key`, `public-key`). If `jwt-keys` is absent it generates an ephemeral key pair; if `auth-credentials` is absent no initial admin is created.

```sh
kubectl -n travel create secret generic auth-credentials \
  --from-literal=username=admin \
  --from-literal=password='<strong-admin-password>'

# Optional stable JWT signing keys (base64 DER/PEM values, same format as .env)
kubectl -n travel create secret generic jwt-keys \
  --from-literal=private-key="$(grep '^JWT_PRIVATE_KEY=' .env | cut -d= -f2-)" \
  --from-literal=public-key="$(grep '^JWT_PUBLIC_KEY=' .env | cut -d= -f2-)"
```

`payment-service` reads optional `payment-credentials` keys `stripe-secret-key`, `paypal-client-id`, `paypal-client-secret`. Restart deployments after creating/updating secrets:

```sh
kubectl -n travel rollout restart deployment/auth-service deployment/payment-service
```

### Verify

```sh
kubectl -n travel get pods -o wide
kubectl -n travel rollout status deployment/user-service
kubectl -n travel logs -f deployment/user-service
```

Health check through port-forward:

```sh
kubectl -n travel port-forward svc/user-service 18082:8082
# another terminal:
curl -i http://127.0.0.1:18082/actuator/health
```

Frontend:

```sh
kubectl -n travel port-forward svc/frontend 18080:80
# another terminal:
curl -i http://127.0.0.1:18080/
curl -i http://127.0.0.1:18080/healthz
```

Ingress Controller routing: `/` -> `frontend:80`, `/api` and `/.well-known` -> `api-gateway:8080`.

### Troubleshooting

- `ImagePullBackOff` with `401 Unauthorized`: GHCR package is private -> make it public or create `ghcr-pull` and attach it to the ServiceAccount.
- `ImagePullBackOff` with `not found`: image/tag was not pushed to GHCR.
- `no match for platform in manifest`: image was built for arm64 (e.g. on `devops-lab`) -> rebuild with `--platform linux/amd64`.
- Rollout timed out: inspect `kubectl -n travel describe pod -l app=<service>` and `kubectl -n travel get events --sort-by=.lastTimestamp`. `rollout undo` fails on a first deploy because there is no previous revision.

## DevOps stack (Vault, Jenkins, SonarQube, Sonar PostgreSQL)

```sh
cd infra/docker
cp .env.example .env
# set DOCKER_GID via: getent group docker | cut -d: -f3
# edit SONAR_DB_USER / SONAR_DB_PASSWORD

docker compose -f docker-compose.devops.yml up -d vault              # Vault only
docker compose -f docker-compose.devops.yml up -d jenkins            # Jenkins only
docker compose -f docker-compose.devops.yml up -d sonarqube          # SonarQube only
docker compose -f docker-compose.devops.yml up -d postgres-sonarqube # Sonar DB only
docker compose -f docker-compose.devops.yml up -d                    # all
docker compose -f docker-compose.devops.yml ps
docker compose -f docker-compose.devops.yml logs -f vault
docker compose -f docker-compose.devops.yml down
docker compose -f docker-compose.devops.yml down -v
```

Endpoints: Vault `http://127.0.0.1:8200`, Jenkins `http://127.0.0.1:8084`, SonarQube `http://127.0.0.1:9000`.

## Vault initialisation (after starting Vault)

```sh
docker exec -it vault sh
export VAULT_ADDR=http://127.0.0.1:8200
vault operator init
vault operator unseal    # run 3 times
vault login
sh /vault/bootstrap.sh
```

See [VAULT_FOR_FIRSTT_TIME.md](VAULT_FOR_FIRSTT_TIME.md) for the full Vault setup.

## Health checks

```sh
curl http://localhost:8080/actuator/health
curl http://localhost:8081/actuator/health
curl http://localhost:8082/actuator/health
curl http://localhost:8083/actuator/health
curl http://localhost:8084/actuator/health
```
