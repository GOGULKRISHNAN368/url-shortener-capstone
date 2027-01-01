# Shortly implementation checklist

- [x] Inspect initial branch and working tree, run Maven, lint and build, and record baseline findings.
- [x] Create feature/microservices-aws from dev, retaining uncommitted files. No commit or push.
- [x] Recheck the numeric aggregate regression and live GET and HEAD against PostgreSQL. See BASELINE_REPORT.md.
- [x] Retain monolith, extract three independent Maven builds and Dockerfiles. Two redirect instances share one image.
- [x] Separate databases and roles, outbox, ownership projection, click receipts and RS256. Rehearse copying V5 data. See DATABASE_MIGRATION.md for limits.
- [x] Start Docker Compose and Nginx, build frontend, verify public GET, HEAD, protected routes, expiry, replay and the failure scenarios in TEST_REPORT.md.
- [x] Seed and count 600,000 synthetic links and projection rows. Measure PostgreSQL plans and a bounded local k6 sample.
- [x] Add aliases, creation controls, campaigns, QR export, imports, external keys, preview and opt-in health checks. Partial verification only.
- [ ] Browser sign-in, refresh lifecycle, authenticated creation and rendered dashboard, real CSV workflow and QR decoding. Complete security review and the comparative load matrix.
- [ ] Resolve stale negative cache races, slow Redis fallback, safe link editing and removal, and final release automation.
- [x] Write and validate Terraform and run the mock-provider topology test. Document Mumbai pricing and estimated cost.
- [ ] Owner confirmed rotation. Identity and ViewOnlyAccess verified. Pending credit coverage, plan restrictions, quotas and complete live plan.
- [ ] Checkpoint 1 remains blocked. No provisioning or external deployment without explicit approval.
- [ ] Deploy approved resources, verify HTTPS, authentication, data, monitoring and smoke tests.
- [ ] Checkpoint 2 requires approval before cloud load and failure tests.
- [ ] Complete verification, interview guide, cost reviews and backup inventory.
- [ ] Checkpoint 3 requires approval before cleanup. Verify remaining billing exposure afterward.

## V13 resume

- [x] Add owner-only PATCH and DELETE by code, reserved tombstones and revision-keyed Redis entries. PostgreSQL must be available to check revisions. Rebuild link before redirect. Rotation confirmed before access.
- [x] Focused tests and frontend lint/build passed. tests/e2e/revisions.cjs verified both replicas and Kafka projection for synthetic create, edit and tombstone. Authenticated browser flow remains pending.
- [x] Live plan limited to VPC, routes, security groups and ECR (49 add, 0 change, 0 destroy). No apply. Redis outage retest 23–35 ms. Redis restored.
- [x] Owner confirms Free plan through 2027-06-30, USD 100 credit and USD 0 month spend. ECS reports ACTIVE FARGATE in Mumbai. Expanded targeted live plan excluding CloudFront policy reads succeeded with 67 additions, zero changes or deletions. No apply.
- [ ] Resume after owner reviews infrastructure/aws/planning-access.json. Retry CloudFront policy reads, Fargate/VPC/EC2 quotas. Verify plan eligibility separately. Obtain origin DNS, certificate, secret references and release inputs before full plan. Browser sign-in still pending. No provisioning approval.

- [x] Owner confirmed MSK unavailable and requested private EC2 Kafka. Mumbai t3.small is Free Tier eligible and offered in 1a/1b/1c. EC2 quota read denied. Estimate $41.14. No resources created.
- [x] ShortlyPlanningAccess verified. Mumbai standard EC2 quota 8 vCPUs, Fargate On-Demand 8 vCPUs, VPC 1 of 5 used. Both compute pools need 2 vCPUs at steady state. No running instances or ECS clusters observed. Fargate launch eligibility unproven.
- [x] Full untargeted live-provider preview 101 add / 0 change / 0 destroy with placeholder release inputs. No apply. Isolated Kafka bootstrap and three TLS clients passed. See infrastructure/aws/bundle/README.md and infrastructure/aws/iam/README.md.
- [x] Provisioning approved. Five deployer policies verified. CloudFront private origin, encrypted local release, frontend and three service builds prepared. Live activation preview with real inputs passed with 116 additions and zero changes or deletions.
- [ ] Follow infrastructure/aws/iam/README.md for owner IAM and state protection, then replan each stage. Verify private bootstrap, Fargate, HTTPS, OAuth and 600,000 synthetic records on AWS.
