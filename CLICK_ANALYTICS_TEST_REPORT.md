# Shortly Click Analytics Test Report

Date: 2026-12-31

## Result

The click-count bug was fixed and the complete local redirect-to-dashboard flow was verified.

Root cause: `ClickAnalyticsProcessor` passed the aggregate flags as string values (`"0"` and `"1"`) to PostgreSQL `BIGINT` columns. PostgreSQL rejected the aggregate insert, rolled back each transaction, and the Kafka error handler moved the events to `shortly-click-events-dlt`. Redirects still returned `302`, so the failure was initially visible only as a dashboard count that stayed at zero.

## Fix

`ClickAnalyticsProcessor.updateDailyAggregate` now passes `long` values to `likely_human_clicks`, `bot_clicks`, `suspicious_clicks`, and `unknown_clicks`.

Added `ClickAnalyticsProcessorTest` to prevent a regression where aggregate parameters become strings again.

## Infrastructure

| Component | Result |
|---|---|
| PostgreSQL `5432` | Passed; connected, Flyway schema version 5 |
| Redis `6379` | Passed |
| Spring Boot `8080` | Passed; health endpoint returned 200 |
| React/Vite `5173` | Passed; root returned 200 |
| Kafka `9092` | Passed; topic and consumer available |
| Kafka UI `8090` | Passed; returned 200 |
| `ANALYTICS_ENABLED` | Enabled by the application default |
| `ANALYTICS_VISITOR_HMAC_SECRET` | Configured locally; value not included in this report |
| GeoLite2 | Not configured; location values correctly reported as `Unknown` |

Existing containers and volumes were preserved. Kafka was stopped and started once for the controlled recovery test and is running again.

## Acceptance flow

The existing link `UOwLQjwrK` was used without following its external destination. No analytics rows were manually inserted.

| Step | Measured result |
|---|---:|
| Initial `click_events` count | 0 |
| One valid GET | 1 |
| Three additional valid GET requests | 4 |
| HEAD request | 4; unchanged |
| Replay of an already-processed event ID | 4; unchanged |
| Four controlled bot/missing-UA requests | 8 |
| Stable post-recovery retry | 9 |

Every valid redirect returned HTTP `302` with the correct destination `Location` header. Invalid short-code input returned `400` and created no click event.

## Kafka verification

- `shortly-click-events` had the observed test events.
- `shortly-click-events-dlt` contained the pre-fix failed events, whose DLT headers identified the PostgreSQL type error.
- `shortly-analytics-consumer` had active consumer assignments and zero lag after recovery.
- Replaying the same event ID did not change either `click_events` or `link_daily_analytics`, confirming idempotency.

## PostgreSQL and API verification

After the controlled requests, PostgreSQL and the protected APIs agreed:

- Total clicks: `8`
- Likely-human clicks: `5`
- Bot requests: `3`
- Estimated unique visitors: `5`
- Per-link total: `8`
- Per-link unique visitors: `5`
- Daily timeline total: `8`
- Traffic breakdown: `LIKELY_HUMAN=5`, `BOT=3`

The following protected endpoints returned successful responses with real database values:

- `/api/analytics/overview`
- `/api/analytics/timeline`
- `/api/analytics/devices`
- `/api/analytics/browsers`
- `/api/analytics/operating-systems`
- `/api/analytics/locations`
- `/api/analytics/referrers`
- `/api/analytics/traffic-types`
- `/api/analytics/top-links`
- `/api/analytics/links/{linkId}`
- `/api/analytics/export`

## Bot and edge-case checks

| Case | Result |
|---|---|
| Googlebot User-Agent | Counted as `BOT` |
| Python requests User-Agent | Counted as `BOT` |
| curl User-Agent | Counted as `BOT` |
| Missing User-Agent | Counted as a valid click; classified by the configured classifier |
| Repeated valid GET | Each request counted separately |
| HEAD | Did not create a click event |
| Invalid short code | No successful click event |
| Missing GeoLite2 database | Processing continued; location was `Unknown` |
| Duplicate Kafka event ID | No second database row or aggregate increment |

These controlled User-Agent tests verify configured heuristics only; they do not prove detection of sophisticated real-world bots.

## Failure and recovery

Kafka was stopped briefly. A valid short URL still returned `302` while Kafka was unavailable, confirming redirect availability is not synchronously dependent on Kafka. One request during the outage and one immediate request during broker startup were not observed in PostgreSQL during the bounded test window, which is consistent with the documented bounded producer-loss window. After Kafka fully recovered, a retry returned `302` and was processed successfully, increasing the count from 8 to 9. Kafka, backend, Redis, PostgreSQL, frontend, and Kafka UI were left running.

PostgreSQL and Redis were not disrupted because the local system already had healthy services and the analytics fix was isolated to the consumer SQL parameters.

## Tests executed

- Backend `mvn.cmd test -q`: passed.
- New numeric aggregate regression test: passed as part of the backend suite.
- Frontend `npm.cmd run lint`: passed.
- Frontend `npm.cmd run build`: passed.
- Live redirect, Kafka, PostgreSQL, protected API, bot, duplicate, HEAD, invalid-code, and Kafka recovery checks: passed as documented above.

## Frontend verification limitations

No Playwright test runner is configured in the frontend package, and no browser automation connector was available in this run. The frontend build and API responses were verified, but a fully automated browser assertion of the rendered count and refresh interaction was not executed. The existing browser session had also shown an invalid Redis `SESSION` cookie earlier; clearing the local cookies and signing in again is required if that stale session recurs.

## Files changed for this fix

- `Backend/src/main/java/com/gogul/urlshortener/analytics/ClickAnalyticsProcessor.java`
- `Backend/src/test/java/com/gogul/urlshortener/analytics/ClickAnalyticsProcessorTest.java`
- `CLICK_ANALYTICS_TEST_REPORT.md`

No commit or push was performed.
