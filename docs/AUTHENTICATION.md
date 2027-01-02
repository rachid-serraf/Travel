# Authentication and Authorization

This document explains how authentication works in the Travel platform: who issues tokens, how services verify them, how refresh tokens work, how keys are distributed and cached, and how the code is organized.

## 1. High-level architecture

`auth-service` is the only service that knows the private signing key and the only service that issues tokens. The API gateway and all business services verify those tokens locally.

```text
                         +----------------------+
                         |      Angular app     |
                         |  login / API calls   |
                         +----------+-----------+
                                    |
                                    | HTTPS / JSON + Bearer JWT
                                    v
                         +----------------------+
                         |     api-gateway      |
                         | verifies JWT         |
                         | forwards request     |
                         +----+------+------+---+
                              |      |      |
              +---------------+      |      +-------------------+
              |                      |                          |
              v                      v                          v
      +---------------+      +---------------+          +---------------+
      |  user-service |      | travel-service|          |payment-service|
      | verifies JWT  |      | verifies JWT  |          | verifies JWT  |
      +-------+-------+      +---------------+          +---------------+
              |
              | admin-only internal call
              v
      +-------------------------------+
      |          auth-service         |
      | users + password hashes       |
      | refresh token hashes          |
      | RSA private key -> signs JWT  |
      | /.well-known/jwks.json        |
      +-------------------------------+
```

Important rules:

- Passwords are hashed with BCrypt in `auth-service`.
- Access tokens are short-lived RS256 JWTs signed by `auth-service`.
- Refresh tokens are opaque random strings, stored only as SHA-256 hashes in the database.
- The private RSA key stays in `auth-service` (loaded from Vault/env in production, or generated ephemerally in local development).
- Every protected service validates the JWT signature, issuer, expiration, and role locally.
- The gateway does not inject or modify the JWT. It checks the incoming `Authorization: Bearer <token>` header and forwards it unchanged to the target service.
- Each downstream service validates the same token again.

## 2. Roles and authorization

Roles come from `common-security`:

```java
public enum Role {
    ADMIN,
    MANAGER,
    TRAVELER
}
```

Role hierarchy:

```text
ROLE_ADMIN > ROLE_MANAGER > ROLE_TRAVELER
```

The role is stored in the JWT `role` claim. `JwtAuthoritiesConverter` converts it to Spring Security authorities and expands inherited roles.

In Phase 1, every non-public API requires `ADMIN`. That means:

- `TRAVELER` -> authenticated, but `403 Forbidden` on admin endpoints.
- `MANAGER` -> authenticated, but still `403 Forbidden` on Phase 1 admin endpoints.
- `ADMIN` -> allowed.
- Missing/invalid/expired token -> `401 Unauthorized`.

Ownership helpers in `SecurityUtils` are ready for Phase 2, where `MANAGER` / `TRAVELER` can access their own `travel.managerId` or `payment.userId` resources.

## 3. Code organization (layered architecture)

Each backend service uses package-by-layer under its base package. The `*Application` class stays at the package root so Spring Boot component scanning covers all subpackages.

### `auth-service`

```text
com.travel.auth
  AuthServiceApplication
  bootstrap/
    AdminBootstrap              creates the initial admin at startup
  config/
    AuthConfig                  Clock, BCrypt encoder, JWT encoder/decoder
  controller/
    AuthController              public login/refresh/logout endpoints
    CredentialController        admin-only internal credential endpoints
    JwksController              public JWKS endpoint
  dto/
    LoginRequest, RefreshRequest, TokenResponse
    CreateCredentialRequest, CredentialResponse
  exception/
    ApiExceptionHandler         maps exceptions to JSON error responses
    BadCredentialsException, InvalidRefreshTokenException, ...
  model/
    AuthUser                    login identity, email, password hash, role, gender, enabled flag
    RefreshToken                hashed refresh token, expiry, revoked flag
  repository/
    AuthUserRepository
    RefreshTokenRepository
  security/
    JwtKeyProvider              loads/generates RSA key pair, computes key id
  service/
    AuthService                 login/refresh/logout/credential business logic
    JwtService                  signs access tokens and exposes public JWKS
```

### `common-security`

Shared resource-server security configuration used by the gateway and every service.

```text
com.travel.security
  config/
    CommonSecurityAutoConfiguration   servlet + reactive security chains, decoders
    SecurityProperties                security.jwt and public-path configuration
  error/
    RestAuthenticationEntryPoint      401 JSON response (servlet)
    RestAccessDeniedHandler           403 JSON response (servlet)
  jwt/
    JwtAuthoritiesConverter           role claim -> granted authorities
  model/
    Role                              ADMIN, MANAGER, TRAVELER
  util/
    SecurityUtils                     current user / owner-or-admin helpers
```

### Other services

The same layer structure is used across the remaining modules:

```text
com.travel.gateway
  config/GatewayRoutesConfig
  controller/GatewayController
  service/GatewayService

com.travel.user
  client/AuthServiceClient
  controller/UserController
  dto/
  model/User
  repository/UserRepository
  service/UserService

com.travel.trip
  controller/TravelController
  model/Travel
  repository/TravelRepository
  service/TravelService

com.travel.payment
  controller/PaymentMethodController
  model/PaymentMethod, Provider
  repository/PaymentMethodRepository
  service/PaymentMethodService
```

Layer rule of thumb:

- `controller`: HTTP boundaries, validation, status codes only.
- `service`: business rules and transactions.
- `repository`: persistence access only.
- `model`: JPA entities/enums.
- `dto`: request/response contracts.
- `config` / `security`: framework wiring and cross-cutting security.
- `client`: calls to another service.

## 4. Access token format

`auth-service` signs access tokens with RS256 (RSA + SHA-256). Default lifetime is 15 minutes.

Example JWT header:

```json
{
  "alg": "RS256",
  "kid": "base64url-sha256-of-public-key"
}
```

Example claims:

```json
{
  "iss": "travel-auth",
  "sub": "8f0de4e0-1c6f-4d0f-9c1b-3f4e4a9a0a10",
  "iat": 1760000000,
  "exp": 1760000900,
  "jti": "5e2a1b6e-0e5d-4e75-964d-7a2a0f8c9d20",
  "role": "ADMIN",
  "username": "admin"
}
```

Claim meanings:

| Claim | Meaning |
| --- | --- |
| `iss` | Issuer, configured as `travel-auth` |
| `sub` | User ID (UUID) shared between `auth-service` and `user-service` |
| `iat` | Issued-at time |
| `exp` | Expiration time |
| `jti` | Unique token ID |
| `role` | `ADMIN`, `MANAGER`, or `TRAVELER` |
| `username` | Login username |
| `gender` | `MALE` or `FEMALE` |
| `email` | Login email when configured |

The `kid` header is important: it identifies which public key verifies the signature. In this implementation `kid` is derived from the public key, so a changed key pair automatically gets a new `kid`.

## 5. RSA signing, JWKS, and verification

### Key bootstrap

`JwtKeyProvider` creates or loads the RSA key pair once when `auth-service` starts:

```text
security.jwt.private-key (env/Vault) present?
  yes -> parse PKCS#8 private key
         public key from security.jwt.public-key, or derived from private key
  no  -> generate ephemeral 2048-bit RSA key pair (development fallback)

compute kid = base64url(SHA-256(public key encoded bytes))
build Nimbus RSAKey with alg=RS256, use=sig, kid
```

The in-memory `RSAKey` contains both private and public parts. `getPublicJwkSet()` calls `toPublicJWK()`, which strips the private part.

### Signing

`JwtService` builds the claims and header, then `AuthConfig`'s `NimbusJwtEncoder` signs the token with the private key:

```text
header { alg: RS256, kid: <key-id> } + claims -> signature with private key -> JWT
```

### Publishing public keys

`JwksController` exposes:

```text
GET /.well-known/jwks.json
GET /api/auth/.well-known/jwks.json   (through the gateway auth route)
```

Response shape:

```json
{
  "keys": [
    {
      "kty": "RSA",
      "kid": "base64url-sha256-of-public-key",
      "use": "sig",
      "alg": "RS256",
      "n": "base64url-modulus",
      "e": "AQAB"
    }
  ]
}
```

`n` and `e` are the public key components. There is no private component (`d`).

### Verifying in gateway and services

`CommonSecurityAutoConfiguration` configures Spring Security resource servers:

- Servlet services use `NimbusJwtDecoder.withJwkSetUri(...)`.
- Reactive gateway uses `NimbusReactiveJwtDecoder.withJwkSetUri(...)`.
- The JWKS URL comes from `security.jwt.jwk-set-uri`.

For every incoming protected request, the resource-server filter:

```text
1. Reads Authorization: Bearer <jwt>
2. Decodes the JWT header and reads kid
3. Looks for a matching public key in its in-memory JWKS cache
4. If no matching key is cached:
      GET security.jwt.jwk-set-uri
      parse the JSON key set
      cache the public keys in memory
      find the key with matching kid
5. Reconstructs the public key from n + e
6. Verifies the RS256 signature locally
7. Validates exp, iat, and iss
8. Converts role claim into ROLE_<ROLE> authorities
9. Applies authorization rules (Phase 1: hasRole("ADMIN"))
```

No service calls `auth-service` to validate every token, and the private key is never shared. Services only fetch the public key set when their cache is empty, expired, or does not contain the token's `kid`.

### Caching behavior

Caching is performed inside Spring Security/Nimbus, not by custom code in this repository.

Servlet services (`user-service`, `travel-service`, `payment-service`):

- Nimbus `RemoteJWKSet` uses `DefaultJWKSetCache` in memory per service JVM.
- Default refresh time: 5 minutes; default lifespan: 15 minutes.
- A token with an unknown `kid` triggers an immediate JWKS refetch.
- Concurrent refreshes are coordinated so only one fetch happens at a time.

Reactive gateway:

- Spring's `ReactiveRemoteJWKSource` caches the parsed `JWKSet` in memory per gateway instance.
- A token with an unknown `kid` triggers a refetch and replaces the cache.
- Restarting the gateway clears the cache.

The cache is not shared through Redis or the database. Each service instance has its own memory cache and discovers new keys independently.

### Key rotation

Services are not notified when `auth-service` changes keys. Rotation is discovered lazily:

```text
1. auth-service restarts with a new key pair (or Vault issues it a new key)
2. the new key has a new kid
3. auth-service signs new tokens with kid=new
4. an old token still has kid=old and may verify with the cached old key
5. the first request carrying kid=new hits a service whose cache only has old
6. the service sees unknown kid, refetches JWKS, gets new, and verifies
7. downstream services do the same independently
```

Old access tokens stop validating once a service no longer has the old key in its cache/JWKS. They then receive `401`, and the Angular client attempts a refresh.

For normal restarts, configure `JWT_PRIVATE_KEY` / `JWT_PUBLIC_KEY` from Vault so the key pair stays the same. For true rotation, publish both old and new public keys during the overlap window so old tokens continue validating for their remaining lifetime.

Important: multiple `auth-service` instances must share the same signing key from Vault/env. If each instance generates an ephemeral key, tokens signed by one instance cannot be verified with another instance's JWKS.

## 6. Login flow

Endpoint: `POST /api/auth/login`

```json
{
  "username": "admin",
  "password": "AdminPass123!"
}
```

Flow:

```text
1. AuthController receives LoginRequest
2. Find AuthUser by username; missing user -> 401 invalid_credentials
3. Verify password with BCrypt; mismatch -> 401 invalid_credentials
4. Disabled account -> 403 account_disabled
5. JwtService creates 15-minute RS256 access token
6. AuthService creates a random 32-byte refresh token
7. SHA-256(refresh token) is saved to refresh_tokens with expiry and revoked=false
8. Raw access + refresh tokens are returned to the client
```

Response:

```json
{
  "accessToken": "eyJ...",
  "refreshToken": "random-base64url-token",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "userId": "...",
  "username": "admin",
  "role": "ADMIN"
}
```

The raw refresh token is returned only once. The database stores only its hash. The frontend keeps tokens in memory (not `localStorage`), so a page reload requires logging in again.

## 7. Protected request flow

Example: `GET /api/users` from Angular.

```text
1. Angular auth interceptor attaches:
     Authorization: Bearer <accessToken>
2. Request reaches api-gateway
3. Gateway verifies signature/kid/exp/iss/role against cached JWKS
4. No token -> 401; non-admin -> 403
5. Gateway forwards the original Authorization header to user-service
6. user-service verifies the same token again
7. user-service returns user data
8. Any 401 from a downstream call causes Angular to refresh once and retry
```

The gateway is a verifier and router, not a token issuer or token modifier.

## 8. Refresh token flow

Endpoint: `POST /api/auth/refresh`

```json
{
  "refreshToken": "random-base64url-token"
}
```

Default refresh-token lifetime is 7 days (`security.jwt.refresh-token-ttl`). Refresh tokens are single-use and rotated:

```text
1. Client sends raw refresh token
2. AuthService hashes it with SHA-256
3. Look up hash in refresh_tokens; not found -> 401 invalid_refresh_token
4. If revoked or expired -> 401 invalid_refresh_token
5. Check user still exists and is enabled
6. Revoke the old refresh token row
7. Issue a brand-new access token and a brand-new refresh token
8. Return both to the client
9. Reusing the old refresh token now fails with 401
```

Angular's interceptor handles the normal expiry case:

```text
API call returns 401
  -> call /api/auth/refresh once
  -> store new accessToken + refreshToken
  -> retry original request with new accessToken
  -> if refresh fails -> clear in-memory session and redirect to login
```

## 9. Logout flow

Endpoint: `POST /api/auth/logout`

```json
{
  "refreshToken": "random-base64url-token"
}
```

Flow:

- Hash the submitted refresh token.
- If found, mark it `revoked=true`.
- Always return `204 No Content` (logout is idempotent).

Logout revokes the refresh token immediately. The already-issued access token remains valid until its `exp` claim (at most 15 minutes). This is why access-token lifetime is short.

## 10. Credential lifecycle and `user-service`

`auth-service` owns sign-in data (`username`, email, password hash, role, enabled flag). `user-service` owns profile data (`name`, email, gender). They share the same user UUID.

Admin-only internal endpoints:

```text
POST   /api/internal/credentials               create username/password/role
DELETE /api/internal/credentials/{id}          disable user + revoke refresh tokens
DELETE /api/internal/credentials/{id}/permanent delete credentials + refresh tokens
```

Creating a user through `user-service`:

```text
1. ADMIN calls POST /api/users through the gateway
2. user-service validates request and checks email uniqueness
3. user-service forwards the ADMIN Authorization header to auth-service
4. auth-service creates AuthUser and returns the generated UUID
5. user-service saves User profile using that same UUID
6. if profile save fails, user-service calls permanent credential delete as rollback
```

Deleting a user through `user-service`:

```text
1. Find profile
2. Disable credentials in auth-service and revoke all refresh tokens
3. Delete profile only if credential disable succeeded
```

Disabled users:

- login -> `403 account_disabled`
- refresh -> `401 invalid_refresh_token` because disable revoked refresh tokens
- existing access tokens continue until expiry

## 11. First admin bootstrap

`AdminBootstrap` runs at `auth-service` startup:

- Reads `FIRST_ADMIN_USERNAME`, `FIRST_ADMIN_PASSWORD`, and optional `FIRST_ADMIN_EMAIL`.
- If password is not configured and the admin does not exist, logs a warning and creates nothing.
- If the username already exists, does nothing.
- Otherwise creates an `ADMIN` user with a BCrypt-hashed password.

In production, Vault bootstrap seeds `secret/travel/first-admin`. Locally, `.env` supplies the values.

## 12. Rate limiting

Login rate limiting is intentionally not implemented in `auth-service`. It is planned to be added at the `api-gateway` layer later.

## 13. Public endpoints and security rules

Public endpoints are configured per service via `security.public-paths`:

```text
POST /api/auth/login
POST /api/auth/refresh
POST /api/auth/logout
GET  /.well-known/jwks.json
GET  /api/auth/.well-known/jwks.json
GET  /actuator/health
GET  /actuator/health/**
     /error
```

Everything else requires a valid token with `ADMIN` role in Phase 1.

The gateway routes public auth paths to `auth-service`. All services run as stateless resource servers:

- No server-side HTTP session.
- No form login or HTTP Basic.
- CSRF disabled because Bearer-token APIs are stateless.
- `401` and `403` are returned as JSON.

## 14. Error responses

Example `401`:

```json
{
  "status": 401,
  "error": "unauthorized",
  "message": "Authentication is required"
}
```

Example `403`:

```json
{
  "status": 403,
  "error": "forbidden",
  "message": "You do not have permission to access this resource"
}
```

Auth business errors use specific codes:

| Status | `error` | When |
| ---: | --- | --- |
| 400 | `validation_failed` | Request validation failure |
| 401 | `invalid_credentials` | Wrong username or password |
| 401 | `invalid_refresh_token` | Missing, expired, revoked, or unknown refresh token |
| 403 | `account_disabled` | Valid password but account disabled |
| 409 | `username_exists` | Duplicate username on credential creation |
| 404 | `not_found` | Credential ID not found |

## 15. Configuration and Vault

Main `auth-service` settings:

```yaml
security:
  jwt:
    issuer: travel-auth
    private-key: ${JWT_PRIVATE_KEY:}
    public-key: ${JWT_PUBLIC_KEY:}
    access-token-ttl: 15m
    refresh-token-ttl: 7d
  first-admin:
    username: ${FIRST_ADMIN_USERNAME:admin}
    password: ${FIRST_ADMIN_PASSWORD:}
    email: ${FIRST_ADMIN_EMAIL:}
```

Verifier settings (gateway and other services):

```yaml
security:
  jwt:
    issuer: travel-auth
    jwk-set-uri: http://localhost:8081/.well-known/jwks.json
```

In Docker Compose the JWKS URL points to `http://auth-service:8081/.well-known/jwks.json`.

Vault bootstrap seeds:

```text
secret/travel/jwt          JWT_PRIVATE_KEY / JWT_PUBLIC_KEY
secret/travel/first-admin  FIRST_ADMIN_USERNAME / FIRST_ADMIN_PASSWORD / FIRST_ADMIN_EMAIL
```

## 16. Frontend authentication

Relevant files:

```text
frontend/src/app/core/auth/auth.service.ts       in-memory token/session logic
frontend/src/app/core/auth/auth.interceptor.ts   adds Bearer header, refreshes on 401
frontend/src/app/core/auth/auth.guard.ts         protects /dashboard
frontend/src/app/pages/login/login.component.ts  login form
frontend/src/app/pages/dashboard/dashboard.component.ts dashboard + logout
```

Behavior:

- Login calls `/api/auth/login`; tokens are held in memory.
- Interceptor adds `Authorization: Bearer <accessToken>` to API requests.
- On `401`, interceptor calls `/api/auth/refresh` once, updates tokens, and retries.
- If refresh fails, session is cleared and the user is sent to `/login`.
- `adminGuard` blocks `/dashboard` without an authenticated ADMIN session.
- Dev server proxies `/api` and `/.well-known` to the gateway.

## 17. Tests

All tests, including Spring context/security integration tests, are Spock specifications under `src/test/groovy/**/*Spec.groovy`.

Backend tests cover:

- `auth-service`: admin bootstrap, BCrypt hash, login claims, refresh rotation/logout, JWKS public-only response, 401/403, expired/altered tokens, admin credential lifecycle.
- `common-security`: role hierarchy expansion, ownership helpers.
- `api-gateway`: 401 without token, 403 for traveler, admin access, expired/altered token.
- `user-service`: 401/403 rules, user creation ID propagation and rollback, credential disable before profile delete.
- Angular: auth service/session behavior.

Run everything from `services/`:

```sh
./gradlew test
```

Run frontend checks from `frontend/`:

```sh
npm run test:ci
npm run build
```
