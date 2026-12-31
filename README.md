# Travel
Distributed travel management platform built with microservices, PostgreSQL, Neo4j, Jenkins CI/CD, Ansible IaC, SonarQube, and Vault-backed security.

Backend services are under [services](services/README.md). The service modules use Spring Boot, Gradle, Spock, and Google Jib.

Authentication architecture, token/JWKS behavior, and refresh-token flow: [docs/AUTHENTICATION.md](docs/AUTHENTICATION.md).

Kubernetes/k3s deployment walkthrough: [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).

## Local infrastructure

Copy [.env.example](.env.example) to `.env`, replace the development credentials, then start PostgreSQL and Neo4j:

```sh
cp .env.example .env
docker compose up -d postgres neo4j
docker compose ps
```

PostgreSQL is published only on `127.0.0.1:5432` and Neo4j on `127.0.0.1:7474`/`127.0.0.1:7687` by default. All services share a single PostgreSQL database (`POSTGRES_DB`) and data is stored in Docker volumes.

For a service run directly on the host, Gradle loads variables from `.env` automatically:

```sh
cd services
gradle :user-service:bootRun
```

Each Spring `application.yml` imports `.env` directly and reads its database, Neo4j, and provider values using `${VARIABLE:default}` placeholders, so no shell export is required. Environment variables set in the shell still override `.env`.

Stop the infrastructure with `docker compose down`. Add `-v` only when local database data should also be deleted.

## Git workflow

See [docs/Git Workflow.md](docs/Git%20Workflow.md) for branch and commit-message conventions and local hook setup.
