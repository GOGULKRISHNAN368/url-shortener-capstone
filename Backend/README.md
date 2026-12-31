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
the same `JWT_SECRET_BASE64` and PostgreSQL database across every backend
instance.

Spring Session JDBC stores the temporary OAuth authorization request in the
shared database, so the callback does not depend on sticky load-balancer
sessions. JWT API authentication remains stateless. Logout clears the browser
cookie; already-issued JWTs remain valid until their short expiration because
stateless JWTs are not individually revocable.

The Vite development proxy forwards `/api`, `/oauth2`, and `/login` to port
8080. For a separately deployed frontend, set `VITE_API_BASE_URL` in the
frontend environment to the backend origin and keep `FRONTEND_ORIGINS` and
`FRONTEND_BASE_URL` aligned with the real frontend origin.

In a second terminal, run the frontend from `Frontend` with `npm install` and
`npm run dev`; open `http://localhost:5173` and use Continue with Google.

## Data migrations and existing links

Flyway creates `users`, adds a nullable `urls.user_id` foreign key, and adds the
per-user idempotency table. Existing URL rows are deliberately left unowned so
they are neither assigned to an arbitrary user nor exposed in authenticated
dashboards. Newly created rows always receive the authenticated user ID. Public
redirects at `/r/{shortCode}` remain available without login.
