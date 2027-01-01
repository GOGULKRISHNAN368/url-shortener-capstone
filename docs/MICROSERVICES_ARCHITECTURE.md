# Shortly service boundaries

```mermaid
flowchart LR
  Browser --> Gateway[Nginx 8080]
  Gateway --> React[Static React build]
  Gateway --> Link[Link 8081]
  Gateway --> R1[Redirect 8082]
  Gateway --> R2[Redirect 8083]
  Gateway --> Analytics[Analytics 8084]
  Link --> Main[(url_shortener)]
  R1 --> Views[Read-only views]
  R2 --> Views
  Views --> Main
  Link --> Redis
  R1 --> Redis
  R2 --> Redis
  R1 --> Kafka
  R2 --> Kafka
  Link -->|Outbox| Kafka
  Kafka -->|Click receipts| Link
  Kafka --> Analytics
  Analytics --> History[(shortly_analytics)]
  Analytics --> Redis
```

Three services separate the write and authentication boundary, latency-sensitive redirect path and asynchronous reporting workload. A second identical redirect instance adds capacity without duplicating code. This demo uses single infrastructure nodes. Process replication alone cannot make them highly available.

```mermaid
sequenceDiagram
 participant UI
 participant Link
 participant Redis
 participant DB
 participant Kafka
 participant Reports
 UI->>Link: Google sign-in
 Link->>Redis: Store state and refresh family
 Link-->>UI: HttpOnly cookies
 UI->>Link: CSRF + idempotent create
 Link->>Link: Validate and call Safe Browsing
 Link->>DB: Reserve worker tick, insert URL, outbox and request
 Link->>Redis: Invalidate after commit
 Link-->>UI: Short URL
 Link->>Kafka: Publish pending lifecycle rows
 Kafka->>Reports: Apply newer revision
 UI->>Reports: Analytics with signed cookie
 Reports->>Reports: Verify RS256 and check local owner
```

```mermaid
sequenceDiagram
 participant Browser
 participant Redirect
 participant Redis
 participant DB
 participant Kafka
 participant Analytics
 Browser->>Redirect: GET or HEAD through Nginx
 Redirect->>Redis: Rate check and lookup
 opt Cache miss
 Redirect->>Redis: Acquire bounded lock
 Redirect->>DB: Read view
 Redirect->>Redis: Cache with jitter
 end
 Redirect->>Redirect: Validate code, expiry and destination
 opt Protected
 Redirect->>DB: Fetch BCrypt hash for comparison
 end
 opt Successful GET only
 Redirect--)Kafka: Queue click
 end
 Redirect-->>Browser: 302 no-store
 Kafka->>Analytics: Click event
 Analytics->>Analytics: Deduplicate, enrich and aggregate atomically
```

The read-only view couples redirect deployment to link migrations. A future independent read model must preserve immediate expiration, revocation and password enforcement during lag. Cached access policy is immutable for each code. V13 reads the current revision from the active PostgreSQL view before Redis lookup. Missing links use revision zero. Edits increment the revision, and soft deletion permanently reserves the code. Old positive entries cannot authorize redirects. A PostgreSQL outage now prevents redirect resolution even for warm keys. Shared Redis eviction can invalidate sessions. The single-broker demo can lose clicks during downtime, queue saturation or shutdown. A bounded publisher avoids blocking redirects.

The monolith remains under Backend/src with its original pom.xml. Each sibling service builds with its own pom.xml and Dockerfile. There is no fourth service or shared Java runtime. The duplicate click DTO must evolve compatibly in all three projects.
