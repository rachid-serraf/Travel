# Kubernetes deployment (k3s)

Step-by-step record of how the Travel platform was deployed to the k3s cluster.

## Topology

| Node | Arch | Role | Runs |
| --- | --- | --- | --- |
| `instance-20261210-1906` | `arm64` | control-plane | `postgres`, `neo4j`, some app pods |
| `k3s-worker` | `amd64` | worker (VirtualBox VM) | app pods |

- Namespace: `travel`
- Ingress controller: `ingress-nginx` (IngressClass `nginx`)
- Images: GHCR `ghcr.io/rachid-serraf/travel-<service>:<tag>`
- Databases stay cluster-internal: `postgres:5432`, `neo4j:7687`

Because the cluster has both arm64 and amd64 nodes, app images are published as
multi-arch manifests (`linux/amd64` + `linux/arm64`). This lets the scheduler
place pods on either node.

## Manifests

```text
infra/k8s/
  namespace.yaml
  postgres.yaml
  neo4j.yaml
  api-gateway.yaml
  auth-service.yaml
  user-service.yaml
  travel-service.yaml
  payment-service.yaml
  frontend.yaml
  travel-ingress.yaml
```

`infra/ansible/deploy.yml` runs on the `cloud` inventory host (`devops-lab`),
replaces `travel/<service>:local` with the GHCR image and tag, applies the
manifests, waits for each rollout, and attempts `kubectl rollout undo` on
failure.

## 1. Build and push images

Run on `devops-lab` from the repository root. The Docker build stages use
`$BUILDPLATFORM` so Gradle/Node run natively on the arm64 host while the final
JRE/nginx layers are produced for both target architectures.

```bash
# Backend services
for svc in api-gateway auth-service user-service travel-service payment-service; do
  docker buildx build --platform linux/amd64,linux/arm64 \
    --build-arg SERVICE=$svc \
    -t ghcr.io/rachid-serraf/travel-$svc:v1 \
    --push ./services
done

# Frontend (Angular build + nginx)
docker buildx build --platform linux/amd64,linux/arm64 \
  -t ghcr.io/rachid-serraf/travel-frontend:v1 \
  --push ./frontend
```

If the host cannot build `amd64` layers, install emulation once:

```bash
docker run --privileged --rm tonistiigi/binfmt --install amd64
```

Images can be public on GHCR, or private with an image pull secret (below).

## 2. Secrets

Existing cluster secrets:

- `postgres-credentials` (`username`, `password`)
- `neo4j-credentials` (`username`, `password`)

Create the auth bootstrap secret (values can come from local `.env` for the lab):

```bash
kubectl -n travel create secret generic auth-credentials \
  --from-literal=username=admin \
  --from-literal=password='<strong-admin-password>'
```

Optional stable JWT keys (`auth-service` generates ephemeral keys if absent):

```bash
kubectl -n travel create secret generic jwt-keys \
  --from-literal=private-key="$(grep '^JWT_PRIVATE_KEY=' .env | cut -d= -f2-)" \
  --from-literal=public-key="$(grep '^JWT_PUBLIC_KEY=' .env | cut -d= -f2-)"
```

Optional payment provider secret (`payment-service`):

```bash
kubectl -n travel create secret generic payment-credentials \
  --from-literal=stripe-secret-key='<stripe-key>' \
  --from-literal=paypal-client-id='<paypal-client-id>' \
  --from-literal=paypal-client-secret='<paypal-client-secret>'
```

For private GHCR packages, create a pull secret from the Docker login already
configured on `devops-lab` and attach it to the namespace default ServiceAccount:

```bash
python3 - <<'PY' | kubectl apply -f -
import base64, json, os
cfg = json.load(open(os.path.expanduser("~/.docker/config.json")))
entry = cfg["auths"]["ghcr.io"]
docker_cfg = json.dumps({"auths": {"ghcr.io": entry}}).encode()
print("apiVersion: v1")
print("kind: Secret")
print("metadata:")
print("  name: ghcr-pull")
print("  namespace: travel")
print("type: kubernetes.io/dockerconfigjson")
print("data:")
print("  .dockerconfigjson: " + base64.b64encode(docker_cfg).decode())
PY

kubectl -n travel patch serviceaccount default \
  -p '{"imagePullSecrets":[{"name":"ghcr-pull"}]}'
```

If all packages are public, remove the pull-secret reference instead:

```bash
kubectl -n travel patch serviceaccount default --type=json \
  -p='[{"op":"remove","path":"/imagePullSecrets"}]'
```

## 3. Deploy services

From the repository root on the workstation:

```bash
ansible-playbook -i infra/ansible/inventory.ini infra/ansible/deploy.yml \
  -e '{"image_tag":"v1","services":["auth-service","user-service","travel-service","payment-service","api-gateway","frontend"]}'
```

`image_tag` and `services` are required; `services` must match manifest names in
`infra/k8s/`.

Apply the Ingress separately (it is not a Deployment rollout):

```bash
kubectl apply -f infra/k8s/travel-ingress.yaml
```

Ingress routing:

- `/api` and `/.well-known` -> `api-gateway:8080`
- `/` -> `frontend:80`

## 4. Restart and verify

If pods were created before the image/arch fix, restart the deployments:

```bash
for svc in auth-service user-service travel-service payment-service api-gateway frontend; do
  kubectl -n travel rollout restart deployment/$svc
done

for svc in auth-service user-service travel-service payment-service api-gateway frontend; do
  kubectl -n travel rollout status deployment/$svc --timeout=180s
done
```

Check cluster state:

```bash
kubectl -n travel get deploy,svc,ingress,pods -o wide
kubectl -n travel get events --sort-by=.lastTimestamp | tail -30
```

The nginx ingress controller is a `LoadBalancer` Service with NodePorts:

```bash
kubectl -n ingress-nginx get svc ingress-nginx-controller
```

Test through the ingress NodePort (example `32544`; check the current value):

```bash
BASE=http://127.0.0.1:32544

curl -s -o /dev/null -w '%{http_code}\n' $BASE/
curl -s -o /dev/null -w '%{http_code}\n' $BASE/.well-known/jwks.json
curl -s -o /dev/null -w '%{http_code}\n' $BASE/api/users
curl -s -o /dev/null -w '%{http_code}\n' -X POST $BASE/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"<admin-password>"}'
```

Expected: frontend `200`, JWKS `200`, unauthenticated `/api/users` `401`,
admin login `200`.

Health checks via port-forward:

```bash
kubectl -n travel port-forward svc/user-service 18082:8082
curl -i http://127.0.0.1:18082/actuator/health
```

## 5. Troubleshooting notes

### `ImagePullBackOff` / `401 Unauthorized`

GHCR package is private. Make it public or create `ghcr-pull` and attach it to
the ServiceAccount as shown above.

### `ImagePullBackOff` / `not found`

Image tag was not pushed, or the package does not exist. Check the exact image
and tag from `kubectl -n travel describe pod <pod>`.

### `no match for platform in manifest`

Image was built only for the wrong architecture (for example arm64-only on an
amd64 worker). Rebuild and push with `--platform linux/amd64,linux/arm64`.

### Worker node offline

If `k3s-worker` disappears from Tailscale or stops receiving pods, the scheduler
falls back to the arm64 control-plane node. Check and recover the worker VM:

```bash
VBoxManage list runningvms
ssh -i ~/.ssh/k3s-worker.key -p 2222 worker@127.0.0.1

# on the VM
sudo systemctl status tailscaled
sudo systemctl restart k3s-agent
sudo journalctl -u k3s-agent -n 50 --no-pager
```

On `devops-lab`:

```bash
kubectl get nodes -o wide
tailscale status
```

After the worker is Ready again, restart deployments and delete any stale pods
stuck on the wrong node.

### Rollout timeout and rollback

`deploy.yml` waits 180s per service. On failure it attempts `rollout undo`;
that only works when a previous revision exists (a first deploy has no history,
so the undo is non-fatal and the play still fails with the service name).

Inspect with:

```bash
kubectl -n travel describe pod -l app=<service>
kubectl -n travel logs deployment/<service>
kubectl -n travel get events --sort-by=.lastTimestamp | tail -30
```
