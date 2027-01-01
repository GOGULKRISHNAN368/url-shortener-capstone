# Browser and integration contracts

All browser requests use one origin. Access and refresh cookies are HttpOnly. Send X-XSRF-TOKEN on modifying browser requests after GET /api/auth/csrf. Only Link holds the RS256 private key. Analytics validates issuer, audience, expiry and signature independently. Old symmetric access tokens require sign-in again.

| Method and path | Request and result |
|---|---|
| POST /api/links | JSON destinationUrl, optional alias, expiresAt (ISO offset), password (8 characters minimum and 72 UTF-8 bytes maximum). Idempotency-Key is required. Change the key for any different input. |
| GET /api/links/availability?alias=Demo | Advisory availability. PostgreSQL uniqueness settles concurrent claims. |
| GET /api/links | page, size, search and sort. Click receipts are eventually consistent. |
| GET or HEAD /r/{code} or /{code} | Expired or unknown returns 404. Locked links challenge via HTTP Basic with any username. Only use passwords over HTTPS outside loopback. Browser Basic credentials may persist for the session. |
| GET /api/preview/{code} | Host and heuristic warning, or locked state. No click recorded. Preview is optional. |
| GET or POST /api/campaigns | List counts or create with a JSON name. A campaign includes historical clicks on its current links. |
| PUT /api/campaigns/{id}/links/{code} | Assign or move an owned code. |
| GET /api/campaigns/{id}/links | Filter by campaign, 50 links per zero-based page. |
| POST /api/links/imports | Multipart file with UUID Idempotency-Key. Strict single-column UTF-8 CSV, url header, up to 500 rows, 512 KiB. Quoted commas supported. One worker, 90-second claim, up to three attempts. |
| GET /api/links/imports | Owner's latest 20 jobs. GET /api/links/imports/{uuid}/results returns row number, status and short URL. |
| POST /api/links/keys?scope=links:read | Issue one key. Other scope is links:create. GET lists metadata. DELETE /api/links/keys/{id} revokes. |
| GET or POST /api/external/links | X-Shortly-Key header must match the verb's scope. No cookie authorization. POST also needs Idempotency-Key. Fixed 60 requests per minute per key. |
| GET /api/links/health | Status and monitored links. PUT or DELETE /api/links/health/{code} manages enrollment. Disabled by default. |

Health checks require HEALTH_CHECKS_ENABLED=true and comma-separated HEALTH_ALLOWED_HOSTS. Use only authorized lowercase hostnames. One daily check for an enrolled non-seed unprotected link per scheduler tick, default one minute. The HTTPS HEAD request omits queries, pins the checked public IPv4 address, verifies TLS against the hostname, and never follows redirects. A redirect response is an observation only. DNS lookup uses the platform resolver. No live health probes were authorized or sent.

Existing analytics paths are listed in Backend/CLICK_ANALYTICS.md. QR export uses the public short URL as-is. There is no implicit QR attribution.

PATCH /api/links/by-code/{code} accepts a JSON destinationUrl and repeats Safe Browsing checks. DELETE on the same route marks deleted_at and retains the code. Both require the owner and CSRF token. Revision changes make old Redis entries unreachable even if invalidation fails. Deletion produces an ownerless analytics tombstone.
