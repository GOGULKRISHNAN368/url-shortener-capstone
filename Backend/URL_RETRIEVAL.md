# Shortly URL retrieval and Redis cache

PostgreSQL remains authoritative. The redirect flow is:

```text
GET /r/{shortCode} or GET /{shortCode}
  -> validate Base62 code and rate limit the hashed remote address
  -> read Redis positive/missing cache
  -> on miss, use a per-code Redis lock/local request coalescing
  -> query PostgreSQL by the existing unique short_code index
  -> validate the stored http(s) destination and cache the result
  -> return 302 Location with Cache-Control: no-store
```

`urls.short_code VARCHAR(64) NOT NULL UNIQUE` already provides the required
unique B-tree index. The lookup is parameterized and selects only the fields
needed for redirecting. There are currently no expiry, disabled, deleted,
blocked, password, or other lifecycle fields, so the redirect path does not
invent those semantics.

Positive entries use `shortly:link:v1:{shortCode}`. Missing entries use
`shortly:link:missing:v1:{shortCode}` and a shorter TTL. Lock keys use
`shortly:lock:link:v1:{shortCode}`. Defaults are a 300-second positive TTL,
30-second negative TTL, and up to 30 seconds of jitter. Redis failures,
malformed values, and circuit-open periods fall back to PostgreSQL. Local
request coalescing, the Redis lock, and a bounded database semaphore reduce
stampedes without changing PostgreSQL data.

Link creation invalidates both cache namespaces after its transaction commits.
Public redirects do not require a JWT or refresh session. Responses use 302
rather than 301/308 to avoid permanent client caching, and set `no-store` on
success and errors. HEAD returns the same status and headers without a body.

Stored destinations are revalidated before redirecting: only absolute `http`
or `https` URLs with a host are allowed; userinfo, CR/LF header breaks, and
Shortly self-links are rejected. The remote URL is not synchronously probed.

## Redis inspection and failure test

Use `SCAN`, not `KEYS` or `FLUSHALL`:

```powershell
docker exec shortly-redis redis-cli --scan --pattern 'shortly:link:*'
docker exec shortly-redis redis-cli GET 'shortly:link:v1:REPLACE_WITH_CODE'
docker exec shortly-redis redis-cli TTL 'shortly:link:v1:REPLACE_WITH_CODE'
docker exec shortly-redis redis-cli GET 'shortly:link:missing:v1:REPLACE_WITH_CODE'
```

To test Redis fallback with the existing local service:

```powershell
docker stop shortly-redis
# Request a known /r/{shortCode}; it should still resolve from PostgreSQL.
docker start shortly-redis
```

Redis is also used by OAuth state and refresh sessions, so stopping it affects
authentication tests too. A separate Redis deployment is preferred in
production when cache eviction must not affect sessions.

## Query-plan check

Run this against the target PostgreSQL database with a real code substituted:

```sql
EXPLAIN (ANALYZE, BUFFERS)
SELECT id, original_url, short_code, created_at, user_id
FROM urls
WHERE short_code = 'REPLACE_WITH_CODE';
```

The unique constraint should give the planner a selective index lookup. No
measured plan or latency is claimed without running the command on that DB.

## Development seed and k6 load test

The seed script is local-development-only, requires explicit confirmation,
inserts synthetic destinations in batches, and marks rows with `seeded_at` for
safe cleanup. It does not run during application startup:

```powershell
$env:DEV_SEED_CONFIRM = "YES"
.\scripts\seed-urls.ps1 -Count 1000
.\scripts\cleanup-seeded-urls.ps1
```

It accepts up to 600,000 rows. It is test-data generation, not a production ID
migration. The k6 script uses constant arrival rate and reports checks only;
no benchmark result is claimed here:

```powershell
k6 run -e SHORTLY_BASE_URL=http://localhost:8080/r `
  -e SHORT_CODE=REPLACE_WITH_CODE -e RATE=100 -e DURATION=30s `
  load-tests/redirects.js
```

## Metrics, AWS, and limitations

Actuator exposes health, info, and metrics. `shortly.redirect.*` includes
redirect/Redis/database timers plus cache hit/miss, negative-cache,
rate-limit, lock-contention, corruption, and failure counters. The limiter
hashes the remote address and does not trust forwarded headers by default.

For AWS, set `REDIS_HOST` to a private ElastiCache endpoint, enable TLS and
credentials, keep RDS and Redis private, and preserve the key namespaces. Use
a dedicated cache/session deployment or an eviction policy that cannot evict
authentication sessions. Kafka, click analytics, QR generation, and AWS
infrastructure provisioning are outside this feature.

There is no URL update/delete endpoint or lifecycle-state column yet; no
per-link expiry or password protection exists; there is no click event
pipeline; generated local links remain `/r/{code}` while the backend also
accepts `/{code}`; and the Redis-down limiter uses a bounded per-instance
fallback. These are explicit follow-up features.
