# Shortly click analytics

## Architecture

```text
GET /r/{code} or /{code}
  -> existing Redis/PostgreSQL resolver
  -> 302 response immediately
  -> bounded async producer queue
  -> Kafka shortly-click-events (3 partitions locally)
  -> shortly-analytics-consumer group
  -> Yauaa + bot rules + Redis behavior counter
  -> one PostgreSQL transaction: click_events + link_daily_analytics
  -> authenticated analytics REST APIs -> React Analytics page
                         failures -> bounded retries -> shortly-click-events-dlt
```

Redirect availability is independent of the consumer and analytics database
work. Only immutable bounded metadata is captured before the request returns;
Servlet request objects are never passed to an executor. GET redirects create
events. HEAD, invalid codes, missing links, invalid stored destinations and
rate-limited/failed redirects do not.

## Kafka

The local broker is `localhost:9092`; Kafka UI is `http://localhost:8090`.
Spring creates these topics at startup:

| Topic | Local partitions | Local replication | Purpose |
|---|---:|---:|---|
| `shortly-click-events` | 3 | 1 | Versioned click events |
| `shortly-click-events-dlt` | 3 | 1 | Permanently failed events |

Events use random UUID keys so a viral link does not force every event onto
one partition. Analytics does not require per-link Kafka ordering. Producer
idempotence and acknowledgements are enabled, but this is not an
end-to-end exactly-once claim: a producer callback failure can still leave an
event unpublished, and consumer/database processing is made idempotent with
the unique `event_id`.

The request path uses a bounded executor and an abort-on-full policy. A full
queue increments `shortly.analytics.events.dropped` and logs the event ID;
Kafka send failures increment `shortly.analytics.kafka.publish.failure` and
are logged. There is intentionally no unlimited memory queue. This is the
remaining event-loss window until a durable outbox or local replay spool is
added. Kafka recovery does not make redirects unavailable.

Production should use replication factor 3, `min.insync.replicas=2`, multiple
brokers, TLS/SASL credentials, and monitored consumer lag. The local
single-broker setup is not highly available. If the existing local broker is
not available, use the alternate-port compose file from the repository:

```powershell
docker compose -f .\docker-compose.analytics.yml up -d
$env:KAFKA_BOOTSTRAP_SERVERS = "localhost:19092"
```

That file uses ports 19092 and 18090 specifically so it does not collide with
the existing Shortly Kafka and Kafka UI containers.

## Event schema and privacy

`ClickEvent` is schema version 1 and contains a UUID, link identity, UTC
timestamp, GET method, bounded User-Agent, referrer domain, selected fetch
headers, HMAC-SHA256 visitor identifier, optional GeoLite2 country/city, and a
trusted WAF classification only when explicitly enabled. Cookies, tokens,
passwords, raw headers, and raw IP addresses are not sent to Kafka or stored
in PostgreSQL.

The visitor identifier is HMAC-based over resolved client IP and User-Agent.
Set `ANALYTICS_VISITOR_HMAC_SECRET` to a long random secret. Rotate it by
versioning the secret/configuration and accepting a new identifier namespace;
rotation intentionally starts a new visitor cohort. If the secret is empty,
the identifier is `unknown` and unique-visitor counts remain zero rather than
using an unsafe unkeyed hash.

Forwarded headers are accepted only when the immediate peer is in
`ANALYTICS_TRUSTED_PROXY_ADDRESSES`. WAF headers are not trusted by default.
AWS WAF must strip client-supplied copies and insert its own header at a
trusted ALB; direct backend access must be restricted. Blocked WAF requests do
not reach Spring Boot and require separate WAF telemetry.

GeoLite2 is optional and local-only. Set `GEOIP_DATABASE_PATH` to a licensed
`.mmdb` file. Missing files, localhost/private addresses and lookup errors
produce Unknown locations without affecting redirects. MaxMind database
updates and GeoLite2 licensing are operational responsibilities; the database
is not committed to this repository.

## Persistence and idempotency

Flyway migration `V5__create_click_analytics.sql` creates:

- `click_events`, with unique `event_id`, link foreign key, bounded metadata,
  classification fields and indexes for link/time, visitor/time and traffic
  type.
- `link_daily_analytics`, keyed by `(link_id, analytics_date)` with BIGINT
  counters and `ON DELETE CASCADE` link lifecycle behavior.

The consumer first inserts the event with `ON CONFLICT (event_id) DO NOTHING`.
Only the insertion winner runs Yauaa, bot classification and aggregate updates.
The event update and daily aggregate upsert run in the same PostgreSQL
transaction. Kafka offsets are acknowledged only after the listener returns
successfully. A crash after the database commit but before offset commit is
safe: the replay becomes a duplicate and does not increment counters again.

Transient listener failures retry three times with backoff. Permanent failures
are published to the DLT by `DefaultErrorHandler`; the original offset is not
treated as successfully processed until the recovery callback completes.
Replay should be performed by inspecting/sanitizing the DLT and publishing
selected records back to the primary topic with a new consumer group or after
the original bad condition is fixed. Do not replay blindly into production.

## Classification

Yauaa is initialized once and cached. It supplies device class, browser,
operating system and robot signals. Rule-based scoring adds known automated
client strings, missing navigation headers, trusted WAF signals and a
one-minute Redis frequency counter under `shortly:analytics:behavior:`.
Classifications are `LIKELY_HUMAN`, `BOT`, `SUSPICIOUS` or `UNKNOWN`; scores
are explainable heuristic scores, not probabilities. Shared networks, VPNs,
privacy tools, preview fetchers and changing browsers make visitor and bot
estimates inherently imperfect. Redis behavior failure degrades scoring and
does not fail event processing.

Traffic sources are `DIRECT_UNKNOWN`, `SOCIAL`, `SEARCH` or `REFERRAL` based on
the sanitized referrer domain. A request is never called a QR scan without a
future explicit tracked-source parameter.

## REST API

All endpoints below require the existing JWT/cookie authentication. Ownership
is derived from the JWT subject and every query joins `urls.user_id`; clients
cannot supply an owner ID.

```text
GET /api/analytics/overview?from=YYYY-MM-DD&to=YYYY-MM-DD&linkId=optional
GET /api/analytics/timeline?...&granularity=hour|day|week|month
GET /api/analytics/devices?... 
GET /api/analytics/browsers?...
GET /api/analytics/operating-systems?...
GET /api/analytics/locations?...
GET /api/analytics/referrers?...
GET /api/analytics/traffic-types?...
GET /api/analytics/top-links?...&limit=10
GET /api/analytics/links/{linkId}?from=...&to=...
GET /api/analytics/export?from=...&to=...&linkId=optional
```

Ranges default to the last 30 UTC days, have a 366-day maximum, and respect
the configured retention window. Unique visitors use exact distinct HMAC
identifiers within the selected range; daily unique counts are never summed.
CSV export quotes fields and prefixes formula-like values to reduce spreadsheet
formula injection risk.

## React dashboard

`/dashboard/analytics` is protected by the existing route guard. It displays
real API values only: overview cards, UTC range and link filters, click trend,
device/browser/OS/location/referrer/traffic breakdowns, top links, CSV export,
loading/error/empty states and optional 30-second refresh. Link cards include
real total clicks and estimated visitors from the paginated link query, plus a
View analytics action. No growth percentages or fabricated clicks are shown.

## Verification commands

```powershell
cd Backend
mvn test
cd ..\Frontend
npm run lint
npm run build
docker exec shortly-kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list
```

Authorized redirect load test, without following external destinations:

```powershell
k6 run -e SHORTLY_BASE_URL=http://localhost:8080/r `
  -e SHORT_CODE=REPLACE_WITH_CODE -e RATE=100 -e DURATION=30s `
  load-tests/click-analytics.js
```

For failure testing, stop `shortly-kafka`, issue authorized redirect traffic,
restart it, and inspect producer-failure/dropped metrics and eventual event
processing. Stopping Kafka affects only analytics publishing; Redis and
PostgreSQL redirect resolution remain separate. No benchmark results are
claimed unless the load test is run and recorded.

## AWS readiness and limitations

Externalize Kafka bootstrap/TLS/SASL settings for Amazon MSK, keep RDS,
ElastiCache and Kafka private, put the backend behind an ALB, and use Secrets
Manager for the visitor HMAC secret and credentials. CloudWatch should collect
redirect latency, producer failures/drops, consumer lag, processing latency,
DLT volume and classification counts. WAF-blocked traffic needs WAF metrics.

Current limitations are the bounded non-durable producer loss window, exact
distinct visitor counts that may become expensive at very large scale, local
heuristic bot detection, optional GeoLite2 coverage, no click deletion/retention
job beyond the configured policy, and no production Kafka HA in local Docker.
Future scale work can add an outbox, time-partitioned click tables, scheduled
retention deletion, approximate distinct counting and a dedicated analytical
store.

## File-by-file study guide

- `analytics/ClickEvent.java`: versioned Kafka payload.
- `analytics/ClickEventMetadataExtractor.java`: bounded request metadata,
  HMAC visitor ID, referrer and optional location.
- `analytics/ClickEventProducer.java`: bounded asynchronous producer.
- `analytics/ClickAnalyticsProcessor.java`: listener, idempotency and atomic
  event/aggregate transaction.
- `analytics/DeviceDetectionService.java`, `BotClassificationService.java`:
  Yauaa and explainable traffic classification.
- `analytics/AnalyticsService.java` and `AnalyticsController.java`: owned,
  bounded REST queries and CSV export.
- `V5__create_click_analytics.sql`: event and daily aggregate schema.
- `Frontend/src/pages/AnalyticsPage.tsx` and `api/analytics.ts`: protected
  real-data dashboard and API client.

Interview summary: Kafka decouples redirect availability from enrichment;
bounded submission prevents memory growth; random event keys avoid a viral-link
partition hotspot; unique event IDs plus transactional upserts provide
at-least-once-safe aggregation; HMAC identifiers protect raw IPs; and all
classification/visitor values remain explicitly estimated rather than claims
of certainty.
