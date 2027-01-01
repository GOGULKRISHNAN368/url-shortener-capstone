# URL shortener backend

This is the local Spring Boot API for the URL shortener. It uses PostgreSQL through
the JDBC starter and runs the `urls` table migration automatically with Flyway.

Before starting the API, set the PostgreSQL credentials in the shell running it:

```powershell
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "your-local-postgres-password"
```

The defaults target `jdbc:postgresql://localhost:5432/url_shortener`. Override
`DB_URL` as well if your PostgreSQL port or host is different.

Run from this directory with Maven:

```powershell
mvn spring-boot:run
```

The API listens on `http://localhost:8080` and accepts `POST /api/links` with a
JSON body such as `{ "destinationUrl": "https://example.com" }`. URL creation
requires a signed Shortly session and an `Idempotency-Key` header.

Redis must be running before starting the API. Shortly uses the existing local
Redis service for OAuth state and persistent refresh sessions; it does not use
Redis for ordinary JWT-authenticated API requests.

Before creating links, set `SAFE_BROWSING_API_KEY` in the local `.env` file. The
API checks each destination URL against Google Safe Browsing for malware and
social-engineering threats before generating or saving a short link. Provider
timeouts and failures stop the request instead of treating the URL as safe.

## Google sign-in setup

Copy the example values into `Backend/.env` (never commit that file), generate a
strong Base64 secret, and set:

```powershell
$env:GOOGLE_CLIENT_ID = "your-web-client-id"
$env:GOOGLE_CLIENT_SECRET = "your-web-client-secret"
$bytes = [byte[]]::new(32)
[Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
$env:JWT_SECRET_BASE64 = [Convert]::ToBase64String($bytes)
$env:BACKEND_BASE_URL = "http://localhost:8080"
$env:FRONTEND_BASE_URL = "http://localhost:5173"
```

In Google Cloud Console:

1. Create or select a Google Cloud project.
2. Configure the OAuth consent screen and add test users when required.
3. Create an OAuth client ID for a Web application.
4. Add `http://localhost:8080/login/oauth2/code/google` as the authorized redirect URI.
5. Authorized JavaScript origins are not required by this server-side Authorization Code flow. Add `http://localhost:5173` only if you later add a browser-side Google API integration.

Shortly requests only `openid`, `profile`, and `email`. Google’s verified OIDC
subject is stored as `google_id`; email is profile data, not the identity key.
The success handler issues a Shortly JWT in an HttpOnly cookie, not a Google
access token. State-changing API requests also use the `XSRF-TOKEN` cookie and
`X-XSRF-TOKEN` header.

For production, set `BACKEND_BASE_URL` to the public API origin and register the
matching callback, such as
`https://api.example.com/login/oauth2/code/google`. Set
`AUTH_COOKIE_SECURE=true`, configure the appropriate SameSite policy, and use
the same `JWT_SECRET_BASE64`, Redis, and PostgreSQL database across every
backend instance. If frontend and API are cross-site, use
`AUTH_COOKIE_SAME_SITE=None` together with HTTPS and Secure cookies.

Spring Session Redis stores the temporary OAuth authorization request in the
shared Redis service, so the callback does not depend on sticky load-balancer
sessions. JWT API authentication remains stateless. Refresh sessions are stored
as hashed-token records in Redis and are rotated atomically with a Lua script.
The refresh session has a fixed absolute lifetime (30 days by default), so
rotation does not silently extend it forever.

The Vite development proxy forwards `/api`, `/oauth2`, and `/login` to port
8080. For a separately deployed frontend, set `VITE_API_BASE_URL` in the
frontend environment to the backend origin and keep `FRONTEND_ORIGINS` and
`FRONTEND_BASE_URL` aligned with the real frontend origin.

In a second terminal, run the frontend from `Frontend` with `npm install` and
`npm run dev`; open `http://localhost:5173` and use Continue with Google.

## Persistent authentication architecture

The browser stores two HttpOnly cookies:

- `shortly_access_token`: a 15-minute Shortly JWT containing the internal user
  ID, issuer, audience, issued-at time, and expiration.
- `shortly_refresh_token`: a cryptographically random refresh token with a
  maximum 30-day session lifetime.

The access token is validated locally by every backend instance. Redis is not
queried for a valid access-token request. When the access token is missing or
expired, the frontend calls `POST /api/auth/refresh`. The backend hashes the
refresh token with SHA-256, atomically deletes the old token, creates one
replacement with the same family and original expiry, and sets both cookies
again. Reusing an already-rotated token is treated as replay and revokes the
entire token family.

Refresh-session Redis keys use this namespace by default:

```text
shortly:auth:{refresh}:<sha256-token-hash>
shortly:auth:{refresh}:family:<family-id>
shortly:auth:{refresh}:used:<sha256-token-hash>
```

The `{refresh}` hash tag keeps related keys in one Redis Cluster slot for a
future ElastiCache cluster deployment. Redis values contain only token hashes,
internal IDs, session/family IDs, timestamps, and TTL-backed metadata; raw
refresh tokens and JWTs are never stored or logged.

## Redis Insight and CLI verification

Open Redis Insight at `http://localhost:5540`, connect to the existing Redis
instance, and search for:

```text
shortly:auth:{refresh}:*
```

After login, open the refresh-token hash key. It should contain fields such as
`userId`, `sessionId`, `familyId`, `createdAt`, and `expiresAt`; the key suffix
is a SHA-256 hash, not the browser token. The key TTL should be close to 30
days. After a refresh, the old key should disappear and a new hash key should
appear with the original remaining TTL. After logout, the active refresh key
should be gone.

Safe CLI inspection commands use `SCAN`, never `KEYS` or `FLUSHALL`:

```powershell
docker exec shortly-redis redis-cli --scan --pattern 'shortly:auth:{refresh}:*'
docker exec shortly-redis redis-cli TTL 'shortly:auth:{refresh}:REPLACE_WITH_HASH'
docker exec shortly-redis redis-cli HGETALL 'shortly:auth:{refresh}:REPLACE_WITH_HASH'
```

Do not paste Redis output containing credentials, cookie values, or other
secrets into tickets, screenshots, or logs.

## Authentication API contracts

`GET /api/auth/me` returns the authenticated Shortly profile and returns `401`
for a missing or invalid access token.

`POST /api/auth/refresh` reads the HttpOnly refresh cookie, rotates it, issues
a new access token, and returns `{ "status": "refreshed" }`. It returns `401`
for an invalid, expired, revoked, or replayed session and `503` when Redis is
temporarily unavailable.

`POST /api/auth/logout` revokes the refresh session when present and clears both
cookies. It does not require a valid access token. Redis failures return `503`
instead of claiming that server-side revocation succeeded. Previously issued
stateless access JWTs can remain valid until their short expiration; this design
does not add an access-token blacklist.

## Redis production requirements

For production Redis, configure authentication and TLS with `REDIS_USERNAME`,
`REDIS_PASSWORD`, and `REDIS_SSL=true`, and set connect/command timeouts. Use
durable AOF or an equivalent persistence policy, replication with automatic
failover, memory limits, monitoring, and an eviction policy that cannot evict
authentication sessions unexpectedly. A dedicated Redis deployment or separate
logical service for authentication is preferable to sharing an eviction-prone
URL cache. ElastiCache can be adopted by changing connection configuration;
refresh-session business logic remains unchanged.

## Testing the authentication lifecycle

From `Backend`, run:

```powershell
mvn test
```

The Redis lifecycle test uses the existing local Redis service when available
and covers hashed storage, TTL, rotation, replay-family revocation, concurrent
rotation, and logout revocation. The frontend checks remain:

```powershell
cd ..\Frontend
npm run lint
npm run build
```

For a manual lifecycle check, log in, verify the refresh key and TTL in Redis
Insight, wait for or locally configure a short access-token lifetime, reload the
dashboard to trigger refresh, verify the old key is unusable, then log out and
confirm the active key is removed. The pending URL flow continues to use the
existing idempotency key, so authentication restoration and refresh retries do
not create duplicate short links.

## Data migrations and existing links

Flyway creates `users`, adds a nullable `urls.user_id` foreign key, and adds the
per-user idempotency table. Existing URL rows are deliberately left unowned so
they are neither assigned to an arbitrary user nor exposed in authenticated
dashboards. Newly created rows always receive the authenticated user ID. Public
redirects at `/r/{shortCode}` remain available without login.
