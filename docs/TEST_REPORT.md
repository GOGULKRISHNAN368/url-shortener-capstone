# Local verification · 2026-12-31

The original baseline is separate. This report concerns the four-process split stack. No AWS endpoint was tested.

| Check | Observed result |
|---|---|
| Maven | 20 link-service tests including five opt-in PostgreSQL tests, seven redirect and three analytics. Thirty executions including the shared cache tests in both modules. Passed across the respective runs. No coverage figure. |
| PostgreSQL test fixture | Separate temporary PostgreSQL container. Campaign ownership, import idempotency and owner isolation, scoped API keys and revocation, monitoring policy and concurrent Snowflake workers passed. The CSV worker test mocked link creation. The key test mocked Redis and link listing. |
| JWT | Fresh test keys. Analytics accepted a valid RS256 token and rejected an unrelated signing key, wrong issuer or audience, absent expiry and expired token. |
| React | Lint and production build passed. Vite warned about a roughly 811 kB JavaScript chunk. npm warned about engine compatibility on this Node installation. Browser interaction remains untested. |
| Images | Three non-root multi-stage builds, both redirect containers using shortly-redirect:local. Four application readiness checks healthy. |
| Nginx | Frontend 200. Anonymous requests for links, overview, keys, imports, health, campaigns and external list returned 401. Preview returned only the synthetic host and flags. |
| Live analytics | Two GETs and a HEAD increased Demo325001 from 42 to 44 after recovery. Location and no-store verified. Replaying one earlier Kafka event left the daily total at five. |
| Controls | Separate synthetic fixtures inserted directly into the local database. Root and /r routes denied missing or wrong passwords, allowed the correct password, denied subsequent unauthenticated HEAD and returned 404 for expired links. These tests exercise enforcement, not browser creation. |
| Permissions | Redirect could SELECT its view and could not update public.urls. Analytics could not connect to the link database. |
| Terraform | init with backend disabled, format, validate and one mocked topology plan passed. The database initializer was not run on RDS. |

## Controlled local outages

Each component was restored. With one redirect stopped the gateway continued to return 302. With analytics stopped redirects continued and the pending click reached PostgreSQL after restart. A Kafka outage returned 302 in 13 ms on a warm link. One of six successful GETs during the last fault series had no corresponding event at the post-recovery check. Event delivery is best effort before broker acceptance.

Redis unavailable still returned 302 in 5.08 seconds after tuning, previously 6.28 seconds. Database unavailable returned 302 for a cached code and 503 for a cold code after 3.08 seconds, previously about 20 seconds. These are individual measurements. A temporary Compose network change interfered with one recovery attempt. The original network was restored, and an unused empty shortly-split-v2 network remains. The isolated SQL fixture container and its temporary rows were discarded after testing. No preexisting data was removed.

## Outstanding verification

Manual browser login, persistent session rotation after refresh, authenticated dashboards, alias races, full Safe Browsing creation, campaign and CSV browser workflows, actual external key requests, QR decode, cache stampede and invalidation races, HTTPS monitoring, CSRF and dependency/container scanning remain incomplete. No outreach to third-party destinations was used in the redirect tests.

## V13 follow-up

Focused LinkServiceTest, WorkspaceDatabaseTest, redirect tests and frontend build/lint passed. Owner checks used a temporary PostgreSQL fixture. The two-replica revision test injected synthetic changes via SQL, leaving old cache keys in place. Both replicas returned 404, then the first and second destinations, then 404. Kafka projected both URLs and cleared ownership. Password and expiry checks passed. Smoke clicks went from 44 to 46. Redis outage samples returned 302 in 34.4, 34.5 and 22.8 ms after rejecting disconnected commands, avoiding failed cache fills and backing off rate-limit retries. Redis was restored. These are three samples only. The old database-outage cache-hit result no longer applies. V13 reads a PostgreSQL revision before each lookup and must fail closed if that read fails. OAuth initiation returned 302 to accounts.google.com with the expected localhost callback. Completing sign-in requires browser interaction.
