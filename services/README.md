# Travel service skeletons

This Gradle multi-project contains five Spring Boot module skeletons using Java 21, Spock test dependencies, and Google Jib. Implementations are intentionally omitted.

| Module | Port | Skeleton contents |
| --- | ---: | --- |
| `api-gateway` | 8080 | Boot app, Gateway dependency and route configuration, empty controller/service |
| `auth-service` | 8081 | `AuthUser` entity with `Role`, empty controller/service/repository |
| `user-service` | 8082 | `User` entity, empty controller/service/repository |
| `travel-service` | 8083 | `Travel` entity, empty controller/service/repository |
| `payment-service` | 8084 | `PaymentMethod` entity and provider enum, empty controller/service/repository |

Repositories are empty marker interfaces; no CRUD operations are implemented. Controllers and services are empty. JWT authentication, account management, Neo4j synchronization, and Stripe/PayPal calls have not been implemented.

## Environment and build tasks

Copy the repository `.env.example` to `.env` before starting infrastructure or services. Spring `application.yml` files already read credentials and URLs through `${VARIABLE:default}` placeholders.

For services run directly on the host, export the variables once:

```sh
set -a
. ../.env
set +a
gradle test
gradle :user-service:bootRun
gradle :api-gateway:jibDockerBuild
```

Docker Compose reads `.env` automatically. Do not commit `.env`; it is ignored by Git.
