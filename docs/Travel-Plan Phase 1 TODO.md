# Travel-Plan: Phase 1 TODO

Step-by-step plan for the Travel Management System (infrastructure + Admin Dashboard), running on Kubernetes. Each step says what to do and why, and which audit item it satisfies.

## Phase 0: Decisions (before any code)

1. **Pick the stack.** Suggested: Spring Boot (Java) for the services and Angular for the frontend, since Phase 2’s resources point there. Change it if you prefer something else.
2. **Decide the microservices (by business domain).** The audit asks whether boundaries match business functions.
   - `api-gateway`: single entry point, JWT check, routing
   - `auth-service`: login, JWT issue, roles
   - `user-service`: user CRUD (PostgreSQL)
   - `travel-service`: travel CRUD (PostgreSQL), with an event to sync to Neo4j
   - `payment-service`: Stripe and PayPal, payment method CRUD
   - `frontend`: Admin Dashboard
   - Each service owns its own schema or database, so services can be deployed independently.
3. **Decide the roles now.** Use ADMIN, MANAGER, and TRAVELER in the auth model from day one. Only ADMIN is used in Phase 1, but this saves rework later.

## Phase 1: Repo and workflow

4. **Create the repo structure.** A monorepo with `/services/*`, `/frontend`, `/infra/ansible`, `/infra/k8s`, `/infra/docker`, and `/docs`.
5. **Protect `main`.** Require PRs, at least one approval, and passing Jenkins checks. The audit checks this.
6. **Set conventions.** Branch names (`feature/user-crud`), PR titles, and Java naming (PascalCase classes, camelCase methods). Add a PR template.

## Phase 2: Local environment (Docker)

7. **Write a Dockerfile per service.** Use multi-stage builds, a non-root user, and a small base image.
8. **Write `docker-compose.yml` for local dev.** Include PostgreSQL, Neo4j, and the services. Keep the databases on an internal network with no public ports.
9. **Bootstrap each service.** Add a health endpoint (`/actuator/health`) for the Kubernetes probes later.

## Phase 3: Kubernetes

10. **Pick a cluster.** Use k3s or minikube on your Oracle server or locally. k3s is lighter and works well on a single VM.
11. **Write manifests** (or Helm charts or Kustomize) per service:
    - `Deployment` with `replicas: 2` or more, giving you the load balancing and failover the subject requires
    - `Service` (ClusterIP) for internal access
    - Readiness and liveness probes, plus resource requests and limits
12. **Deploy the databases as StatefulSets.** Use PersistentVolumeClaims and ClusterIP services only, so they can’t be reached from outside.
13. **Add an Ingress controller** (nginx or Traefik) in front of the gateway. This is where TLS terminates.
14. **Use ConfigMaps for config and Secrets for credentials.** Connect Vault later (step 22).
15. **Test failover.** Delete a pod during a load test and confirm the service stays up. The audit asks you to demonstrate this.

## Phase 4: Ansible

16. **Write playbooks that provision the server.** Install Docker and k3s, configure the firewall, and set up users.
17. **Write playbooks that deploy the stack.** Apply the manifests, Jenkins, SonarQube, and logging.
18. **Make them idempotent.** Running them twice must not break anything. Use modules like `apt`, `k8s`, and `template`, not raw `shell`. You’ll need to explain one playbook line by line, so keep them readable.

## Phase 5: CI/CD

19. **Install Jenkins and SonarQube** (in Kubernetes or Docker, deployed via Ansible).
20. **Write a `Jenkinsfile`.** Stages: build, unit tests, SonarQube scan with a quality gate, Docker image build and push, then deploy to Kubernetes. Trigger it on every PR.
21. **Keep SonarQube clean.** Fix vulnerabilities and deprecated libraries as you go, because the audit checks the report on recent PRs.

## Phase 6: Security

22. **Add HashiCorp Vault.** Store DB passwords and Stripe/PayPal keys there, and have services read them at startup.
23. **Enable TLS** with cert-manager and Let’s Encrypt on the Ingress. This needs your domain (rachidserraf.com is already on Cloudflare).
24. **Apply least privilege.** Use Kubernetes `NetworkPolicies` so only the right services reach the databases, and give each service its own DB user with limited rights.
25. **Hash passwords** with BCrypt and validate all input. Phase 2’s audit checks SQL injection and XSS, so use parameterized queries from the start.

## Phase 7: Logging and tracing

26. **Pick one stack.** Loki + Grafana is lighter than ELK.
27. **Add a correlation ID.** The gateway generates a trace ID per request and every service logs it. Micrometer Tracing handles this, and it answers the audit question about tracing a request across services.

## Phase 8: Application features

28. **Auth service.** JWT login, role claims, and gateway validation. Every API must reject non-admin users.
29. **User CRUD.** Build it end to end first (backend, tests, UI) as the pattern for the rest.
30. **Travel CRUD.** Fields are destinations, dates, duration, activities, accommodation, and transportation. Model child tables with cascading deletes.
31. **Payment method CRUD plus Stripe and PayPal** (sandbox keys).
32. **Neo4j sync.** On travel and user changes, publish an event (Kafka or simple REST) and write nodes and relationships to Neo4j. Your PostgreSQL schema and your Neo4j graph model both need a clear explanation for the audit.
33. **Unit tests for every feature,** and a global error handler so errors return clean responses.
34. **Angular Admin Dashboard.** It must be responsive and work in Chrome and Firefox.

## Phase 9: Audit preparation

35. **Run a load test** with k6 or JMeter to show load balancing.
36. **Write docs:** the setup guide, both DB schemas, an architecture diagram, and the deployment steps. This is a bonus item, and it also prepares you to explain everything.
37. **Optional bonuses:** E2E tests, extra observability.

## Suggested order

Do steps 1-9 first. Then build **one vertical slice** (user-service through gateway, Docker, Kubernetes, Jenkins) before the other services. That way the infrastructure is proven early, and the remaining services just repeat the pattern.
