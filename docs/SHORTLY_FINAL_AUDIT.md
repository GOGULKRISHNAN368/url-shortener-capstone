# Shortly production demonstration and handoff

Functional deployment accepted on January 1, 2027. The owner completed Google sign-in, dashboard access, link creation, redirection, analytics and logout in the live browser.

## Architecture and release

The React build is served over HTTPS at https://main.d35mfyjhi8emb8.amplifyapp.com. Amplify app d35mfyjhi8emb8, branch main, release 2 serves static assets and applies Frontend/amplify-rewrites.json. Browser API, OAuth, login callback and redirect requests stay on this origin. API Gateway HTTP API qmfotpqr6k forwards through its VPC link to the internal ALB, which routes to ECS Fargate in ap-south-1. There is one link task, one analytics task and two redirect tasks. RDS PostgreSQL holds link and analytics databases. Redirects use a reader view and Redis cache. EC2-hosted Kafka carries events to analytics consumers. Task execution roles retrieve runtime secrets.

For a release, build Frontend with its lockfile and npm run build. Archive the contents of dist at ZIP root with forward-slash paths. Upload via Amplify CreateDeployment and its presigned URL, call StartDeployment and wait for GetJob success. Verify the JS and CSS referenced by the served HTML, dashboard deep links and a real redirect. Preserve the public origin in ECS and the Google callback at /login/oauth2/code/google. Backend releases use immutable ECR images, a revision cloned from the live service and a rolling deployment. Reconcile Terraform with the live revisions, external Amplify resources and origin before a future apply. Keep encrypted versioned S3 state and review every saved plan.

## Review demonstration

1. Open /auth, sign in with the authorized Google account and show the dashboard.
2. Create a link to a recognizable HTTPS destination. Open the returned short URL and show the 302 Location in browser network tools.
3. Return to analytics and show the new click after consumer processing. Explain that 600,000 synthetic links were verified separately from click events.
4. Log out and revisit the dashboard. Avoid displaying cookies, OAuth codes, request tokens or secrets in presentation captures.

## Audit and owner follow-up

Four desired ECS tasks running, deployments completed. RDS available, private and encrypted. Redis available with encryption at rest and in transit. EC2 system and instance checks OK. API Gateway VPC link AVAILABLE. Live frontend returned 200 and Fresh302 returned 302. Earlier release probes verified two marked public GETs reached Kafka-backed analytics, the daily aggregate matched, cookies had the expected flags and invalid CSRF submissions returned 403.

The named monthly account budget shortly-account-cost reported USD 0 at audit time and has a USD 100 notification baseline. The approved project ceiling is USD 75. Billing can lag, and the month just rolled over. Cost Explorer denied the deployment identity access to daily cross-month totals. The historical USD 41.14 four-day estimate includes a USD 15 reserve and predates the final public edge. At 1 GB served the frontend adds about USD 0.15 before allowances. API Gateway requests, egress, retained storage and runtime beyond 96 hours depend on use. Owner should review December and January gross spend in Billing before extending runtime.

Temporary foundation permissions remain attached. In IAM → Users → shortly-deployer → Permissions, detach ShortlyFoundationIAMExtended and remove the inline ShortlyFoundationIAMTemporary after saving a private copy. AWS denied both operations to the deployer. Detach ShortlyRedirectReleaseAccess if the retained release policy already covers its repository and review demo provisioning policies for removal before leaving the account idle. Runtime execution roles are separate. Restrict future Amplify deployment permissions to the existing app and main branch once creation access is retired.

The production frontend npm audit reported zero known vulnerabilities. Pattern checks on tracked files and the compiled frontend found no matches for the checked AWS key IDs, Google client secrets or private-key headers. Backend/.env is ignored by Git. Coverage excludes Git history, arbitrary secret formats, full JVM/container dependency analysis and external penetration testing. The previously exposed AWS key was reported revoked by the owner.

## Cleanup after separate owner approval

1. Inventory tagged and manually created resources, Amplify, API Gateway, ECS revisions and state. Record retention choices, take approved backups and validate restore before scheduling downtime.
2. Once authorized, disable incoming traffic, drain events and stop service scheduling. Retire the Amplify branch/app and Google callback. Remove API routes, integration and VPC link, then ALB listeners, target groups and load balancer once unused.
3. Review the saved Terraform destroy plan against the approved list. Retire Kafka and its EBS volume, Redis and RDS under the agreed snapshot policy. Wait for managed network interfaces to release before removing endpoints, security groups, subnets and VPC.
4. Review retained ECR images, S3 versions, logs, secrets, snapshots, public addresses, alarms and IAM roles individually. Keep the state backend and owner access until reconciliation is complete. Recheck billing after propagation and at the next billing cycle.
