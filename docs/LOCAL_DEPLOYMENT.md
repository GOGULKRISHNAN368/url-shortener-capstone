# Run the split stack on Windows

Use the repository root, Docker Desktop with Linux containers, Node, Java 21 and Maven. Keep the existing Backend/.env private. For first setup only run `node scripts/init-local.cjs`. It reads the Google and Safe Browsing fields, generates a separate RSA keypair, databases' passwords and a visitor HMAC key, then creates an ignored .env.local with exclusive creation. Keep it private. Changing database passwords there does not change existing PostgreSQL roles.

```powershell
npm.cmd --prefix Frontend ci
npm.cmd --prefix Frontend run build
docker compose --env-file .env.local build link redirect1 analytics
docker compose --env-file .env.local up -d --no-build --wait --wait-timeout 200
docker compose --env-file .env.local exec -T gateway nginx -s reload
```

Open http://localhost:8080 using localhost consistently. Google must allow http://localhost:8080/login/oauth2/code/google. Sign in through the browser. Clear obsolete localhost cookies if the monolith left a session. The split stack uses fresh Redis storage. HS256 access tokens cannot verify with RS256. Reauthenticate after cutover.

Use `docker compose --env-file .env.local ps` to inspect readiness. Reload Nginx after replacing service containers to refresh upstream addresses. Stop with `docker compose --env-file .env.local stop`. Preserve the volumes. Smoke tests require the synthetic fixtures and add test clicks. The controls test adds two marked fixtures per run.

```powershell
powershell.exe -NoProfile -File scripts/seed-split.ps1
node tests/e2e/smoke.cjs
node tests/e2e/controls.cjs
node tests/load/local.cjs
```

The seed script targets only the shortly-split PostgreSQL container and a dedicated synthetic owner. Run during a maintenance window. Do not use it against real data. It locks the table, pauses its lifecycle trigger in a transaction and bulk copies projection rows directly. Existing local infrastructure on 5432, 6379 and 9092 is separate. Docker exposes only loopback application ports, 8081 for links, 8082 and 8083 for redirect, 8084 for analytics. Both redirect replicas use shortly-redirect:local on internal port 8082. The optional compose.jars.yml overlay is for prepackaged local JARs with --no-build.

Test each module with `mvn.cmd -f Backend/link-service/pom.xml test` and substitute redirect-service or analytics-service. Redis test fixtures use host localhost:6379. For SQL integration tests use a fresh disposable instance, no production data, and this test-only credential.

```powershell
docker run -d --rm --name shortly-sql-check --tmpfs /var/lib/postgresql/data -p 127.0.0.1:15438:5432 -e POSTGRES_DB=shortly_test -e POSTGRES_PASSWORD=temporary_fixture_only postgres:17-alpine
$env:SHORTLY_SQL_FIXTURE='yes'
mvn.cmd -q -f Backend/link-service/pom.xml test -Dtest=WorkspaceDatabaseTest
Remove-Item Env:SHORTLY_SQL_FIXTURE
docker stop shortly-sql-check
```

Do not run the database tests against an existing populated database. The test data lives only in the disposable instance.
