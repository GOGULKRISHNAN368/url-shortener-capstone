# Shortly click analytics release

## Contracts and interpretation

Redirect publishes a version 1 click on successful GET redirects. Kafka records retain the existing fields and include optional bounded navigation headers. No required event fields changed. Older events without hints remain readable. Producers do not wait for Analytics classification. Queue or broker failure can still lose events. Monitor publish failures, dropped records and dead letters.

Analytics reads the original event timestamp. DeviceDetectionService uses YAUAA for device, OS and browser. Android Pixel, SM and CPH model identifiers require agreement between an explicit UA identifier and the parsed device name. The derived _deviceModel is written into the existing navigation_headers JSONB during enrichment. It is not a new request header. Other models, older rows and missing geography display Unknown. Treat model names, client hints and browser strings as claims. Geography relies on the existing GeoIP lookup and trusted proxy configuration. No raw address field, new GeoIP vendor or extra API has been added.

Referrers retain host only. Selected search and social hosts map to SEARCH and SOCIAL, other hosts to REFERRAL, and absent hosts to DIRECT_UNKNOWN. A missing referrer cannot establish direct traffic. See [bot classification](BOT_DETECTION.md) for evidence scores and abstention rules.

GET /api/analytics/overview adds returningVisitors. An estimated returning visitor is a known visitor hash with at least two recorded clicks inside the selected UTC period and link scope. This includes automation. It does not establish a repeat visit in a separate session. People sharing device characteristics and an address may merge. Changes to browser or network can split one person. Existing distinct counts exclude the unknown sentinel.

GET /api/analytics/models and /sources use the same owner, from, to and optional linkId as /devices, /browsers, /operating-systems, /locations, /referrers, /traffic-types, /bot-categories and /bot-reasons. Breakdown panels show the leading values. The traffic selector controls trend series. Numeric IDs remain in existing payloads. New exactId strings preserve Snowflake precision through the link cards and filter URLs.

Link Service independently consumes the same Kafka topic into link_click_receipts with event ID deduplication. Assignment uses a bodyless PUT /api/campaigns/{campaign}/links/{code} with JWT cookie and CSRF header. Only the assignment mapping receives the additional PUT origin permission. Both entities must have the same authenticated owner. A single upsert moves a link. Repeating it does not add membership. Campaigns attribute all historical receipts to current membership, including bot traffic. They deduplicate visitors across links. Counts can briefly diverge between services while either consumer catches up.

## Validation

Run Maven test in each service, npm run build and npm run lint in Frontend. Use only disposable fixtures on loopback 15438 and 16389 for the opt-in SHORTLY_WORKSPACE_HTTP_FIXTURE, SHORTLY_SQL_FIXTURE and SHORTLY_BOT_FIXTURE suites. Run the SQL suite separately against a fresh database. For WorkspaceHttpTest set SHORTLY_CAMPAIGN_BROWSER=yes and SHORTLY_PLAYWRIGHT to a local playwright-core module with Edge installed. Build Frontend/dist first and leave port 5173 free. The fixture issues isolated session tokens over stdin, verifies failed CSRF, access renewal, assignment, counts and reload. Run tests/e2e/dashboard-polling.cjs and workspace-import-polling.cjs with BROWSER_EXE set to Edge.

The release test created a synthetic URL against a local Safe Browsing stub and redirected twice without following external locations. Both click events arrived. An Android Pixel 7 Pro browser fixture produced two Phone, Chrome, Android, SEARCH, Google-host referrer and LIKELY_HUMAN results, one unique and one returning visitor. Geography was Unknown. This does not test a physical phone or Google's live safety verdict.

## Rollout and rollback

Use immutable ECR digests with existing task definitions, roles and desired counts. Deploy Analytics first for additive API compatibility, Link for CORS and exact IDs, Redirect for headers and timeouts, then Amplify. Check each steady state, target health and logs before continuing. No DDL or data rewrite is needed. Terraform release image references must be reconciled before any later apply.

Starting revisions on shortly-cluster were shortly-analytics-service:2, shortly-link-service:4, shortly-redirect-service:8 and Amplify main job 4. Roll back frontend first by uploading the archived %LOCALAPPDATA%/Shortly/campaign-native-release/previous-web.zip using a fresh Amplify manual deployment. Restore only affected services in reverse order. Example PowerShell for Redirect follows.

```powershell
aws ecs update-service --cluster shortly-cluster --service shortly-redirect-service --task-definition shortly-redirect-service:8 --profile shortly --region ap-south-1 --query service.serviceName
aws ecs wait services-stable --cluster shortly-cluster --services shortly-redirect-service --profile shortly --region ap-south-1
```

Verify health and click delivery after each change. Never purge Kafka, reset offsets, flush Redis or remove click history during rollback.

## Production release · 2027-01-01

Application commit c82dd93eb4b2ea86fe1eb02ca20529c0eb97295a includes campaign commit f13bf28999b42e9159e7d1a2a5a6292df1bff13b on feature/microservices-aws. ECR repositories shortly/{service}-service use the full application commit as tag. Running task definitions pin these digests.

| Service | Revision | Tasks | SHA-256 |
|---|---:|---:|---|
| Analytics | 3 | 1 | 293515c43b8e3fdf815e3ffafad2850a62517ad76a011f035dbe29249760cfac |
| Link | 5 | 1 | 5bbf60c2014b8a9152e20e258b570257ad3518d5535713b9f3954552b718a6a7 |
| Redirect | 9 | 2 | c6f0bac2d2e0bb5eedae3905942f98c83d99fce8f142ecd26f14784df0ad457f |

Amplify main job 5 succeeded. Live JS and CSS hashes matched the release bundle. All three ECS deployments completed with zero failed tasks. Live campaign preflight allowed the configured origin and rejected an untrusted origin. Protected APIs required authentication. Edge reached the login page and Google authorization endpoint, and the CSRF endpoint returned a token. A single Fresh302 GET returned 302 with no-store. No critical error patterns were found in the sampled rollout logs.

Interactive login and authenticated owner writes require an authorized user session. Partition assignment was visible in CloudWatch, but lag and persisted probe details were unavailable without additional access. The release did not run extra diagnostic ECS tasks. Keep production persistence, forwarding of optional client hints, click reconciliation and physical device accuracy separate from the local results above.
