# Travel service skeletons

This Gradle multi-project contains the Spring Boot services using Java 21, Spock test dependencies, and Google Jib. Authentication and role-based authorization are implemented across the platform.

| Module | Port | Contents |
| --- | ---: | --- |
| `common-security` | - | Shared JWT resource-server rules, `Role` hierarchy, and ownership helpers |
| `api-gateway` | 8080 | Single entry point, JWT verification, routes, CORS |
| `auth-service` | 8081 | Credentials, BCrypt, first admin bootstrap, login/refresh/logout, JWKS |
| `user-service` | 8082 | User profiles keyed by the ID created in auth-service |
| `travel-service` | 8083 | Travel entity with `managerId` ownership field |
| `payment-service` | 8084 | Payment method entity with `userId` ownership field |

## Authentication and authorization

- Passwords are hashed with BCrypt. `auth-service` signs RS256 access tokens for 15 minutes with `sub` (user ID), `role`, `gender`, `username`, `email` when configured, `iss`, and `exp`, plus rotating refresh tokens stored hashed.
- Endpoints: `POST /api/auth/login`, `POST /api/auth/refresh`, `POST /api/auth/logout`, and `GET /.well-known/jwks.json`.
- The first admin is created at startup from `FIRST_ADMIN_USERNAME`, `FIRST_ADMIN_PASSWORD`, and optional `FIRST_ADMIN_EMAIL` (in production, injected from Vault `secret/travel/first-admin`).
- The gateway and every microservice validate the Bearer JWT again with `spring-boot-starter-oauth2-resource-server`.
- Phase 1 allows public access only to login, refresh, logout, JWKS, and health endpoints. Every other API requires `ADMIN`; the shared `RoleHierarchy` is `ADMIN > MANAGER > TRAVELER`.
- Ownership helpers in `common-security` (`SecurityUtils`) enforce `travel.managerId` / `resource.userId` against the JWT `sub` for Phase 2.
- JWT signing keys come from Vault (`JWT_PRIVATE_KEY` / `JWT_PUBLIC_KEY`). When no key is configured locally, auth-service generates an ephemeral RSA key pair for development.
- Creating a user in `user-service` asks `auth-service` for credentials and the ID, then saves the profile; a failed save rolls back the credentials. Deleting a user disables credentials and revokes refresh tokens before deleting the profile.

See [docs/AUTHENTICATION.md](../docs/AUTHENTICATION.md) for the full authentication architecture, JWKS/key-rotation flow, and refresh-token lifecycle.

### Package layout

Services use package-by-layer packages under each service base package (`com.travel.<service>`): `controller`, `service`, `repository`, `model`, `dto`, `config`, and `security`/`error`/`client` where relevant. The `*Application` class stays at the service package root so component scanning covers all layers.

## Environment and build tasks

Copy the repository `.env.example` to `.env` before starting infrastructure or services. Spring `application.yml` files import `.env` directly and read credentials and URLs through `${VARIABLE:default}` placeholders.

For services run directly on the host, no shell export is needed:

```sh
gradle test
gradle :user-service:bootRun
gradle :api-gateway:jibDockerBuild
```

Docker Compose reads `.env` automatically. Do not commit `.env`; it is ignored by Git.
