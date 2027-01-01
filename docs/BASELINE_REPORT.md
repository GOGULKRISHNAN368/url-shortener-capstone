# Shortly baseline · 2026-12-31

Started on dev at 8d319db with tracked edits and untracked analytics, retrieval, UI and test files. The working tree is essential to these results. The branch tip alone cannot reproduce them. No repository AGENTS.md was found.

## Evidence

- Maven test on Java 21 passed. First run executed 11 tests because Redis was offline. After starting Docker Desktop, shortly-redis and shortly-kafka, the rerun executed 18 tests across eight suites. No coverage percentage measured.
- Frontend lint and production build passed. Vite warned about a 793.26 kB JavaScript chunk.
- PostgreSQL on localhost reported 10 links, zero marked seeds, and nine click rows matching nine daily aggregate clicks for the prior report's test code before new requests.
- With Flyway disabled for this check, GET /r/UOwLQjwrK returned 302. A second database read showed ten events and ten aggregate clicks. HEAD returned 302 and both counts remained ten. Neither request followed the destination. The single new test click remains in the local database. Browser login, dashboard rendering, duplicate replay and outage recovery were not independently retested.
- ClickAnalyticsProcessor uses long flags for all four BIGINT classifications. ClickAnalyticsProcessorTest verifies numeric JDBC arguments. A mock cannot establish Kafka delivery or browser rendering.

## Migration constraints

One Spring Boot application owns all controllers. React uses a configurable API base and routes for landing, authentication, dashboard, links and analytics. Preserve the existing cookie, CSRF, Google OAuth, Redis refresh rotation, idempotent link creation, Safe Browsing and public redirect paths. JwtConfig currently uses symmetric signing.

AnalyticsService joins urls for authorization and display. V5 references urls with cascading deletes. Before switching consumers, backfill an analytics-local ownership projection and historical rows, reconcile totals, and verify that an unrelated user cannot access a link. Preserve nullable owners without granting access. Keep the monolith available for rollback. Avoid running old and new consumers in the same group against different databases.

The existing Kafka Compose file advertises localhost port 19092, while the application defaults to 9092. The existing seed script omits user ownership and its cleanup targets every marked batch. Neither script was run. The load scripts disable following redirects.

Creation, redirects and analytics have baseline code and partial tests. Custom aliases, expiry/password controls, campaigns, QR, bulk CSV, scoped API keys, warning pages and scheduled health checks have no verified complete flow. Safe Browsing alone does not establish warning-page support.

Git history filename screening found no tracked *.env, *client_secret*.json or *.pem paths. This does not exclude inline secrets or establish AWS key rotation.
