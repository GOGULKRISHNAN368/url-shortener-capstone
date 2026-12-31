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
JSON body such as `{ "destinationUrl": "https://example.com" }`.

Before creating links, set `SAFE_BROWSING_API_KEY` in the local `.env` file. The
API checks each destination URL against Google Safe Browsing for malware and
social-engineering threats before generating or saving a short link. Provider
timeouts and failures stop the request instead of treating the URL as safe.
