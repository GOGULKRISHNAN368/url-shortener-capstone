# Shortly native bot detection · native-1

Release verification is recorded in [Click analytics](CLICK_ANALYTICS.md). This supersedes the compatibility study below. Classify successful clicks to help owners distinguish automation from plausible visits. Never block, challenge, change the redirect target or promise a verified identity.

```mermaid
flowchart LR
  Browser --> Redirect
  Redirect -->|302| Browser
  Redirect -->|schema 1| Kafka
  Kafka --> Analytics
  Analytics <-->|bounded Lua| Redis
  Analytics -->|UA + navigation + rate + timing + behaviour| Score
  Score -->|single transaction| PostgreSQL
  PostgreSQL --> API --> React
```

## Implementation and operational contract

* Redirect's ClickEventMetadataExtractor reuses the existing async publication path. UUID, UTC time, link ID/code, GET, UA (512), referrer host and a lowercase navigation map (128 characters per value) stay compatible with v1. Accept, language, encoding, Fetch site/mode/dest, purpose and UA/mobile/platform hints are optional. No Authorization, cookies or client IP field. Treat all supplied strings as untrusted. HMAC-SHA256(IP + "|" + UA) is pseudonymous. Identical NAT/browser combinations collide and rotating clients split. Restrict Kafka, database and Redis access as for personal data. Do not log payloads.
* Analytics reuses [YAUAA](https://yauaa.basjes.nl/) 8.3.0 (Apache 2.0, maintained parser with robot rules) for the device robot fallback. Small explicit families label Googlebot/Bingbot, social previews, messengers, monitors, headless agents and HTTP libraries. A curl signature scores 80. These are claims, never authenticated crawlers. StyloBot's raw address and processing-time assumptions conflict with this design. The existing HTTP API lacks direct WAF association. Neither is used.
* For Mozilla GET, HTML document navigation with language and no prefetch purpose supports likely human. A contradictory mobile/platform hint or a document navigation asking only for JSON gives 20 once. Absent fields do not earn risk. Method gates navigation evidence. No cross-method history since only GET redirects are recorded.
* VisitorHistory atomically updates shortly:bot:{HMAC}:events (sorted UUID by event ms) and :links (UUID → link ID) in one slot. ZADD NX ignores replay, pruning both by age and rank. At most 256 IDs per visitor, expiry 365 s from last update. This bounds each visitor, not total visitor cardinality. Watch eviction pressure on shared cache. At time t use [t−300 s,t], ignoring future observations. Skip history for >60 s behind wall clock or visitor watermark, >2 s ahead, or invalid hash. No retrospective reclassification. Redis exceptions pause history 5 s, command/connect defaults 150/300 ms. An outage leaves static signals available.
* Frequency awards 25 once for ≥12/10 s, ≥35/60 s or ≥100/300 s. Timing awards 30 for at least eight adjacent gaps with positive mean and population standard deviation / mean ≤0.08. Nine evenly spaced clicks alone score 30. Behaviour awards 15 once for ≥20 distinct links or ≥12 same-link hits making up ≥80%. Twelve half-second repeats score 70. Different families can still correlate.
* BotPolicy binds app.analytics.bot.* (kebab-case record fields, e.g. threshold, burst-seconds, max-cv, capacity). Change version with weights. Clamp at 100. BOT requires ≥65 and either signature or two positive families. LIKELY_HUMAN requires affirmative navigation without risk or detector errors. Otherwise UNKNOWN. Scores are evidence weights, not probabilities.
* ClickAnalyticsProcessor classifies before TransactionTemplate. INSERT ON CONFLICT on event_id gates enrichment and link_daily_analytics increments. PostgreSQL failure rolls back and propagates to bounded Kafka retry/DLT. Redis may be ahead of SQL, but UUID replay does not add another observation while retained. Events replayed beyond lateness cannot change live history. Monitor dead letters and reconcile dropped producer events. No end-to-end exactly-once guarantee.
* No migration or new index. click_events already provides traffic_type, bot_score, bot_name, detection_reasons (joined positive findings with points), detection_source=native, detection_version and processed_at (processing timestamp proxy). Historical rows remain intact. Unknown includes legacy suspicious which is also reported separately. Review query plans before adding indexes.
* Owner-scoped GET /api/analytics/{overview,timeline,traffic-types,bot-categories,bot-reasons} accepts from/to and optional linkId. Bot-only breakdowns return arrays of label/count pairs grouped by category or complete evidence string. Existing date/link filters apply. Traffic selector isolates chart series only. Overview uses bots/total, including unknown in denominator. Existing visible-page polling remains in place.
* Micrometer shortly.bot.classified by type counts committed events. Rate gives throughput. shortly.bot.classification times scoring including history. Monitor shortly.bot.detector.failures, shortly.bot.late, shortly.analytics.redis_behavior.failures, duplicates, processing failures and DLT counters. Check Kafka group shortly-analytics-consumer per partition separately. Never tag visitor IDs or codes.

## Controlled evaluation

NativeDetectionTest uses 15 scripted bots and six scripted human contexts with neutral parser output. Includes deliberately indistinguishable browser pairs, missing metadata, a burst and simulated signatures. No genuine crawler verification, independent holdout, labelled production traffic or real Playwright session. No tuning on these measurements. UNKNOWN is abstention. Precision, recall, F1 and accuracy below use decided cases only. Last column penalizes every abstention.

|Signals|TP/TN/FP/FN|Unknown|Precision|Recall|F1|Accuracy|Correct / all|
|---|---|---|---|---|---|---|---|
|UA|11/0/0/0|10 (47.6%)|100%|100%|100%|100%|52.4%|
|UA + headers|11/4/0/2|4 (19.0%)|100%|84.6%|91.7%|88.2%|71.4%|
|Full|12/3/0/1|5 (23.8%)|100%|92.3%|96%|93.8%|71.4%|

Full detected 12/15 bots including abstentions (80%). One convincing bot passed as human and the irregular human burst moved to unknown. No demonstrated overall accuracy gain over headers on this tiny sample. Do not extrapolate.


## Local evidence · 2027-01-01

Isolated Docker Desktop project shortly-perf-botbefore, synthetic Demo1, one 0.5 vCPU/1 GiB Redirect, uncapped Analytics, shared host, three Kafka partitions. k6 benchmarks/redirect.js capacity, zero redirect following, 302 check, p95 <200 ms, p99 <500 ms, HTTP failures <1%, no drops. Warm 60 s steps, 100 stopped early on failure. The first startup attempts timed out and one concurrent-build baseline saw 5 failures in 118 and a drop. These are separate from warmed comparisons. Table values in ms. All listed rows had zero HTTP failures. Dropped iterations are unsent work.

|Build|RPS|HTTP count|p50|p95|p99|Dropped|
|---|---:|---:|---:|---:|---:|---:|
|Prior|10|601|10.48|19.04|35.09|0|
|Prior|25|1500|7.68|79.94|116|0|
|Prior|50|3000|22.21|90.70|166.19|0|
|Prior|100|1192|69.85|244.56|395.95|3|
|Native initial|10|600|11.04|174.97|374.64|0|
|Native initial|25|1501|8.14|102.19|201.13|0|
|Native initial|50|3001|15.72|93.73|171.78|0|
|Native initial|100|1098|114.88|900.13|1220|66|

Baseline SQL counts 118 → 719 → 2219 → 5219 → 6415. Native 6495 → 7136 → 8637 → 11638 → 12617. Counts equalled distinct IDs. Earlier traffic crossed sampling boundaries (+4 baseline at 100 and +41 native at 10). At 25 and 50 the deltas imply ≈25 and 50 persisted/s during load. Initial native 100 showed a 119-row shortfall, with Kafka batch expiry confirmed in Redirect logs. Changed asynchronous request/delivery defaults from 300/500 to 3000/10000 ms with finite retries. Producer callbacks log only UUID and exception class and replace the default payload logger. This is best effort and process termination can still lose unpublished events.

50 RPS vicinity snapshots, not averages. Baseline Analytics 51.51% CPU / 566.3 MiB, PostgreSQL 30.59% / 115.1 MiB, Redis 2,111,992 bytes / 180 ops/s, lag zero after stage. Initial native Analytics 59.87% / 562.1 MiB, PostgreSQL 16.10% / 113.1 MiB, Redis 2,678,016 bytes / 14,011 ops/s, lag 6 during load. Replaced per-ID HGET with one HMGET inside Lua. Isolated JVM timer over 100 classifications with full local Redis history averaged 7.524 ms, max 24.543 ms during builds. No comparable pre-change timer.

Restart test used benchmarks/analytics.ps1 in memory with a 64-hex marker and CSV export omitted. Stopped only the isolated consumer, produced 3000 unique events plus 100 verbatim repeats in 6.88 s, then restarted. Observed 3000 persisted in 73.28 s including startup (40.94/s), two consumer IDs, lag zero over three partitions. Total rows 12617 → 15617, all distinct, no missing or duplicate rows in this test. Redis integration also covered out-of-order reads, duplicate IDs, parallel cap, restart and late exclusion. Mock Redis failure preserved strong signatures. No live database outage injected.


### Final optimized build

|RPS|Duration|Completed|p50 ms|p95 ms|p99 ms|Dropped|SQL delta|
|---|---|---:|---:|---:|---:|---:|---:|
|10|180 s|1801|9.27|48.76|55.01|0|1801|
|25|60 s|1500|6.99|68.78|126.75|0|1500|
|50|60 s|3001|5.98|69.79|125.37|0|3001|
|100|≈26 s aborted|2586|48.93|186.09|352.67|3|2595|

No HTTP failures reported in these four stages. 15,633 → 17,434 → 18,934 → 21,935 → 24,530 distinct events. The 100 stage failed the drops gate. Nine more events than completed requests may reflect in-flight work at abort, unproven without request correlation. No publication failure warnings on final Redirect. At 50, Analytics sampled 29.18% / 556.1 MiB, PostgreSQL 13.37% / 118.6 MiB, Redis 2,723,312 bytes / 748 ops/s, lag 3. Short runs, cache locality, hot visitor, variable host contention and changed producer defaults prevent causal or sustainable capacity claims. Repeat on constrained staging with varied visitors and extended soak before rollout.

### Browser and client probes

Separate from the 21-case evaluation, a local HTTP bridge forwarded allowlisted client headers to synthetic Demo290–297 and consumed the 302 without navigating offsite. Playwright headless Edge was BOT. Pixel 5 emulation and Desktop Chrome profile both bypassed detection as LIKELY_HUMAN. Real human and physical mobile validation remain open. Python requests and curl were HTTP clients, declared Googlebot and facebookexternalhit got search/social labels, absent UA gave UNKNOWN. The first Python bridge call timed out on the client but persisted, then a separate retry succeeded. Both had distinct IDs. Final SQL event count, distinct IDs and daily counter sum all 24,539 with lag zero. This does not prove every redirect was captured. Single-link category queries also returned HTTP 200 with scoped results.

### Release gate

The rebuilt services ran for 180 seconds at 10 RPS with both Analytics and Redirect capped at 0.5 CPU locally. 1,801 HTTP completions, no errors or drops, p50 5.60 ms, p95 10.69 ms, p99 37.25 ms. PostgreSQL rose from 24,547 to 26,348 distinct events. Kafka sampled zero lag on all three partitions afterwards. This is a short regression test, not a production throughput commitment.

## Change map and reproduction

* Redirect Service — ClickEventMetadataExtractor.java and ClickEventMetadataExtractorTest.java extend the bounded allowlist and exclude IP-literal referrers. ClickEventProducer.java and application.properties bound asynchronous delivery and avoid payload logging.
* Analytics Service — BotPolicy.java binds validated settings. VisitorHistory.java implements the atomic window. BotClassificationService.java combines evidence. AnalyticsMetrics.java shares the registry. ClickAnalyticsProcessor.java moves classification outside the transaction. application.properties bounds Redis timeouts. AnalyticsService.java and AnalyticsController.java expose owner-filtered breakdowns. Tests are BotClassificationServiceTest.java, ClickAnalyticsProcessorTest.java and NativeDetectionTest.java.
* Frontend/src/pages/AnalyticsPage.tsx adds percentage, category/evidence panels and trend filtering. Breakdown failures leave other results usable. docs/BOT_DETECTION.md and the two PNGs record the decision and observed UI.

PowerShell from repository root, with Java 21, Maven, Docker Desktop and frontend dependencies installed. Use only a disposable Redis on this loopback port.

```powershell
docker run --rm -d --name shortly-bot-fixture -p 127.0.0.1:16389:6379 redis:7-alpine
if ($LASTEXITCODE) { throw "Fixture unavailable" }
try {
  $env:SHORTLY_BOT_FIXTURE = 'yes'
  mvn.cmd -f Backend/analytics-service/pom.xml test
  mvn.cmd -f Backend/redirect-service/pom.xml test
} finally {
  Remove-Item Env:SHORTLY_BOT_FIXTURE
  docker stop shortly-bot-fixture
}
npm.cmd --prefix Frontend run build
npm.cmd --prefix Frontend run lint
```

Use benchmarks/start.ps1 -Project shortly-perf-botcheck -Capacity with freshly built :local images on a clean isolated host. Verify project name, internal network, readiness and synthetic seed. Warm Demo1 and wait for lag zero. Repeat the following command only after passing the previous step, changing RATE to 25, 50 then 100. For the longer run the duration allowlist was extended to 180s in memory only.

```powershell
docker run --rm --network shortly-perf-botcheck_default -v "${PWD}/benchmarks:/bench:ro" -e PROFILE=capacity -e RATE=10 -e WINDOW=60s grafana/k6 run --summary-trend-stats 'med,p(95),p(99)' /bench/redirect.js
```

### Local dashboard evidence

Headless Edge with fixture identity, local static build and 11 real analytics responses (all HTTP 200) through a loopback test bridge. Includes older classifications from the baseline. This checks rendering independently of production login.

![Overview and traffic trends](bot-overview.png)

![Categories and evidence](bot-evidence.png)

## Release gates and rollback

Terraform compute.tf/network.tf specify one Analytics task (512 CPU units, 2048 MiB) and two Redirect tasks (512/1024 each). No cloud measurements or capacity guarantee. No extra worker requested. Check shared Redis headroom, network timeouts, Lua ACLs, Kafka delivery overrides, clocks, CPU throttling, GC, DB pool, lag and listener/DLT counts. Confirm current forwarded-header trust boundaries. With approval, compare **presence only** for allowlisted headers on controlled browser requests before and after Amplify → HTTP API → VPC Link → internal ALB. Local tests cannot confirm AWS forwarding. Never trust claimed crawler names or caller-supplied forwarding headers.

Require separate approval for staging and production. Record current digests/task revisions and Amplify release. Build immutable images, roll Analytics first (accepts old maps), verify ownership and reconciliation, then Redirect and finally frontend. Canary with synthetic links and browser/automated requests. Halt on missing clicks, sustained lag, Redis eviction, HTTP errors or latency regressions. Roll back UI then Redirect then Analytics to recorded revisions. Preserve offsets, database and keys. Let history expire. Do not replay DLT without checking event IDs. Validate old API and dashboards before ending rollback.

## Interview guide

1. **What does BOT mean?** Evidence of automation, including useful previews.
2. **Why classify asynchronously?** Avoid adding a Redis round trip to redirect latency.
3. **Why retain unknown?** Sparse data cannot establish human behaviour.
4. **Why keep LIKELY_HUMAN?** Existing SQL and API clients use that label.
5. **Why reuse YAUAA?** The device parser already supplies robot evidence.
6. **Can a UA verify Google?** No, strings can be forged.
7. **Can browsers be scripted?** Yes, some deliberately look identical to people.
8. **Why avoid missing-header penalties?** Gateways and privacy browsers remove fields.
9. **Why HMAC?** A secret limits offline guessing of low-entropy IP inputs.
10. **What happens on key rotation?** New hashes fragment histories and visitor counts.
11. **Can two people share history?** Yes, with identical UA and public IP.
12. **Why event time?** Kafka catch-up would otherwise look like a burst.
13. **Why cap lateness?** Keep historical replays out of active history.
14. **What about concurrent partitions?** Lua serializes updates per Redis primary.
15. **Why hash tags?** Both keys need one Redis cluster slot.
16. **Why UUID members?** Different clicks can have identical timestamps.
17. **Why ZADD NX?** A retry must not move or duplicate an event.
18. **Why a companion hash?** Count link diversity without exposing link IDs to the scorer.
19. **Why TTL plus capacity?** Expire idle visitors and bound hot visitors.
20. **Why HMGET?** Fetch link associations in one command per window.
21. **Why normalize timing variance?** CV compares regularity across different speeds.
22. **What if mean is zero?** Skip periodicity to avoid division by zero.
23. **Why a minimum sample?** Two clicks cannot establish a rhythm.
24. **Does a burst prove automation?** No, frequency alone gives 25.
25. **How are correlations limited?** Award one score per family across overlapping windows.
26. **Why version rules?** Explain score changes without rewriting historical rows.
27. **Where is durable deduplication?** PostgreSQL's unique event ID.
28. **Why classify before BEGIN?** Avoid holding connections during Redis waits.
29. **What if a consumer dies after commit?** Redelivery hits the insert conflict and skips counters.
30. **Can a 302 lack analytics?** Yes, queue saturation or broker failure can lose a publication.
31. **What measures lag?** Log end minus committed offset per partition.
32. **What does precision omit?** Missed bots and undecided examples.
33. **Why avoid visitor metric tags?** Privacy and time-series cardinality.
34. **What would justify scaling?** Sustained representative load with growing lag and measured resource saturation.


---

## Archive · pre-implementation study (superseded)

The original assessment below describes the prior release only.

# Shortly traffic classification — compatibility decision

**Status: integration paused before implementation.** Shortly remains on `local-heuristics-v1`. No client IPs were added to Kafka. No infrastructure or database change was made.

## Why investigate StyloBot?

Preview fetchers, crawlers and scripts can inflate campaign totals. A click still counts as a request. Any new classification should help an owner interpret it without affecting who gets a redirect. StyloBot is a candidate because it exposes evidence, scores and a self-hosted detection interface. Its suitability for this event stream is unproven.

## Evidence and decision

Reviewed the [repository at f0ac3089](https://github.com/scottgal/stylobot/tree/f0ac3089b5d774ef1af73431ea49e094f7a7e72f), [overview](https://stylobot.net/), [pipeline](https://stylobot.net/docs/how-stylobot-works) and [open-source edition](https://stylobot.net/open-source). Source paths below refer to that revision. Published features may differ by build, policy and available inputs.

* Under `src/Mostlylucid.BotDetection.Api`, `Endpoints/DetectEndpoints.cs` registers authenticated POST /api/v1/detect and /api/v1/detect/batch. `Bridge/SyntheticHttpContext.cs` reconstructs an HTTP context from metadata. The original socket is unnecessary for basic scoring.
* `Models/DetectRequest.cs` requires Method, Path, Headers and RemoteIp. Protocol defaults to https. TLS fields are optional. The bridge only sets the address if parsing succeeds. An invalid string might get through that code, but no supported, calibrated IP-free mode was verified. The gRPC schema also includes remote_ip. Never feed it a hash, an invented address or a proxy's shared address.
* Neither interface inspected supplies original event time. `Orchestration/Atoms/PeriodicityAtom.cs` uses DateTimeOffset.UtcNow. Queue delay, replay, partition reordering and batch processing change observed timing. Requests update engine reputation, so deduplication after scoring cannot undo replay effects.
* `Models/DetectResponse.cs` exposes verdict BotProbability, Confidence, optional BotType, reasons, signals and meta. The boolean IsBot compares probability to a bot floor. A negative result alone provides insufficient evidence of humanity. Ignore recommended blocking actions.

## Current data flow

```mermaid
flowchart LR
  Client --> Amplify --> Gateway[HTTP API] --> VPCLink --> ALB --> Redirect
  Redirect --> Cache[(Redis)]
  Redirect --> View[(PostgreSQL redirect view)]
  Redirect --> Response[302]
  Redirect --> Kafka[shortly-click-events]
  Kafka --> Counts[Link Service receipts]
  Kafka --> Analytics[Analytics consumer]
  Analytics --> Rules[Local heuristics and Redis frequency]
  Rules --> DB[(Analytics PostgreSQL)]
  DB --> API[Owner-scoped analytics API] --> UI[React polling]
```

Redirect's ClickEventMetadataExtractor bounds User-Agent to 512 and selected headers to 128 characters. It keeps Accept, Accept-Language, Sec-Fetch-Mode, Sec-Fetch-Dest, Purpose and Sec-Purpose. ClickEvent also has event UUID, schema version, link ID, code, event time, method, referrer domain, visitor HMAC, location and optional WAF classification. The HMAC combines address and UA. It cannot supply RemoteIp. A code alone does not distinguish /code from /r/code. Do not reconstruct missing paths, full referrers, cookies or authentication headers.

ClientIpResolver accepts the first forwarded token only for configured direct peers (default loopback). This is unsafe when proxies append to attacker-supplied input. Local Nginx overwrites X-Forwarded-For. The inspected AWS HTTP API mapping overwrites X-Shortly-Origin, which authenticates neither viewer identity nor address. No validated viewer IP chain or trusted proxy override was found in compute.tf. Verify each hop including Amplify with spoofed headers in isolation before accepting any address. Keep IP reputation off until provenance and processing are approved.

ClickAnalyticsProcessor currently classifies inside a transactional listener. Event insertion uses ON CONFLICT (event_id) DO NOTHING. BotClassificationService uses UA/device, navigation, Redis frequency and optional trusted WAF signals. The 0–100 heuristic score is not a probability. Current labels are BOT, SUSPICIOUS, LIKELY_HUMAN and UNKNOWN. Missing navigation alone adds ten points and can yield LIKELY_HUMAN. Preserve historical reports and evaluate this explicitly.

## Compatibility matrix

Source names refer to the public core under src/Mostlylucid.BotDetection unless qualified. Resource estimates are relative engineering expectations, not measurements. The IP contract above applies even where individual features could work offline.

| Technique | Public evidence | Needed vs available behind the edge | Async viability | Cost driver |
|---|---|---|---|---|
| User-Agent | UserAgentAtom | Bounded UA present, spoofable | Partial | Low CPU |
| Header consistency | HeaderAtom, HeaderCorrelationAtom | Subset only, ordering and original transport lost | Partial, missing fields can bias scores | Low CPU |
| IP reputation | FastPathReputationAtom, feed coverage unverified | Verified source IP absent | Blocked | Cache and feeds |
| Frequency | BehavioralAtom, exact rate policy unverified | Identity and true intervals needed, HMAC and event time available locally | Replay unsafe in sidecar | Per-identity memory |
| Periodicity | PeriodicityAtom uses interval variability | Original intervals lost on replay | Blocked for faithful timing | History per session |
| Behavioural fingerprint | BehavioralWaveformAtom | Only redirect samples, no full journey | Weak | Session storage |
| JA3 / JA4 | TlsFingerprintAtom and optional TLS DTO | Original client handshake unavailable after termination | Blocked | Edge capture |
| TCP/IP | TcpIpFingerprintAtom | Original socket traits unavailable | Blocked | Packet observation |
| Cookie analysis | CookieBehaviorAtom | Cookies deliberately excluded | Excluded | Session state |
| Markov chains | Markov/RequestMarkovClassifier.cs | Ordered navigation transitions missing | Insufficient context | Transition counts |
| Cosine similarity | FingerprintMatchAtom weighted cosine | Comparable vectors and reference examples missing | Conditional | Vector CPU |
| HNSW | SimilarityAtom and edition documentation | Trained signature index and consistent features needed | Conditional | Index RAM and search |
| FFT | Specific FFT path unverified | Needs time series | Unsupported assumption | Window buffers |
| Coordinated bots | IntentAtom reads coordinated retry hints | Fleet signals and stable identities missing | Full capability unverified | Cross-client state |
| Click fraud | ClickFraudAtom | Click observed, campaign attribution and fraud labels incomplete | No verified fraud verdict | History and correlation |
| AI | Public LLM projects, sidecar model availability unverified | No evaluated model or labelled corpus | Exclude | Model CPU and RAM |

## Proposed alternative pending approval

First ask upstream for a supported stateless, IP-free detector subset with temporal and reputation learning disabled. If unavailable, keep the current heuristics and evaluate StyloBot separately on synthetic requests captured in real time inside a closed test network. Do not start retaining raw viewer addresses to satisfy a DTO. A separate privacy decision would be needed for trusted address collection, retention, access control and deletion.

```mermaid
flowchart LR
  Kafka --> Persist[Short transaction: click and pending assessment]
  Persist --> Claim[Claim bounded work and commit]
  Claim --> Score[Private sidecar call outside transaction]
  Score --> Validate[Validate verdict or use UNKNOWN]
  Validate --> Save[Atomic update by event ID and version]
```

Proposed schema only. Keep click_events immutable. Use one assessment per event and version, initially UNKNOWN, with nullable validated probability, confidence, category, safe reason codes, pinned build ID and UTC assessment time. Index pending work by due time. Update daily owner/link projections once per successful state transition. Move counts from UNKNOWN atomically. Enforce total = HUMAN + BOT + UNKNOWN for each reporting scope. Treat missing assessments as UNKNOWN and preserve legacy suspicious data separately. No backfill or Flyway migration was applied.

Bound workers, queue size and request deadlines. Open a circuit after repeated failures, probe conservatively and finalize timeouts, invalid ranges, unsupported metadata and unavailable responses as UNKNOWN. Avoid automatic replay of uncertain sidecar calls. Recover abandoned claims with expiring leases. Commit Kafka offsets only after durable event storage. Test DB rollback and replay separately from classifier outages. Track unknown rate, latency, breaker state, pending age, lag, duplicates and loss without logging raw payloads.

Preserve ownership checks, filters and visible-only polling. After validation, add three-class filters, percentages with an empty denominator guard, trends, breakdowns and supported categories using the same owner/date scope. No new dashboard or screenshots exist.

## Validation gates

No StyloBot requests were sent. Dataset size 0. TP, TN, FP, FN, accuracy, precision, recall, F1, abstention rate, performance deltas and recovery results are **unmeasured**. No new baseline was run. Existing benchmarks are local measurements of a different pipeline.

1. Split labelled sessions by client and time. Include consented desktop and mobile users, shared IPs, curl, Python, Playwright, simulated crawlers and preview fetchers, missing/imitated UA, partial headers, periodic and burst traffic. Separate verified crawlers from UA impersonation.
2. Compare UA-only, current heuristics and candidate on identical held-out inputs. Fit thresholds on validation data only. Require positive human evidence. Report confusion counts and abstentions by true class, coverage, decided-only metrics and full population denominators.
3. In isolated Docker, disable redirect following. Warm and repeat matched sustained 10, 25, 50 and 100 RPS holds only after prior latency, errors, dropped iterations, resource and lag gates pass. Record p50/p95/p99, throughput, CPU, RAM, DB utilization, detector latency and consumer recovery. Reconcile unique event IDs with stored rows and aggregates. Inject crashes, timeouts, malformed results, duplicate events, consumer restart and database outages.

## Operations and licensing

Terraform defines one Analytics Fargate task at 0.5 vCPU and 2 GiB. Headroom is unknown. Test the pinned source build locally before choosing limits. Compose should use an internal network, no published detector ports and a separate secret for service authentication. Sidecar Program.cs maps /health and guards non-loopback binding. Verify the actual listener and health probe in the built artifact. Never enable insecure binding. Keep the container nonessential on ECS with loopback communication and independent readiness. Avoid a hard dependency that stops analytics. Roll back via feature flag and prior task revision. No AWS changes, hence zero incremental spend from this review. Unchanged task size and count would add no Fargate compute allocation, but logs, storage and any resizing need pricing after measurement.

The [pinned LICENSE](https://github.com/scottgal/stylobot/blob/f0ac3089b5d774ef1af73431ea49e094f7a7e72f/LICENSE) is GNU AGPL version 3. Commercial use is possible subject to compliance. Preserve notices and license when conveying copies and meet applicable corresponding-source requirements for binaries. Section 13 requires a prominent opportunity for remote users interacting with a modified version to obtain its corresponding source without charge. Separate processes do not settle combined-work questions. Obtain company legal approval for deployment, integration boundaries, distribution and data processing. Commercial management features have separate terms.

The sidecar project references Fluid.Core, Grpc.AspNetCore, Serilog.AspNetCore, Serilog.Sinks.Console and core/API projects. Before release inventory transitive packages, feeds, model rights and base images, verify provenance, scan an SBOM and pinned image for vulnerabilities, run non-root and restrict filesystem and egress. No vulnerability clearance is claimed.

## Interview questions

* **Why classify after redirect?** A slow detector must never delay navigation.
* **Why distinguish unknown?** Sparse or conflicting observations cannot verify human intent.
* **Why can a replay distort results?** Consumer scheduling changes interarrival times and can update reputation more than once.
* **Why not reuse the visitor hash?** It supports grouping but provides no validated network address.
* **Why separate persistence and scoring?** Short transactions free database connections during network waits. Unique event keys and guarded transitions prevent repeated counter increments.
* **What proves production readiness?** A supported input contract, privacy and license review, held-out accuracy, stable lag under sustained load and recovery tests with reconciled event IDs.
