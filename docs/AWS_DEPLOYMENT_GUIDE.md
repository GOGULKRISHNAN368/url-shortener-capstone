# AWS deployment status

Provisioning is approved. Follow the [current owner and deployment guide](../infrastructure/aws/iam/README.md). The release uses CloudFront HTTPS and a private ALB. The earlier DNS, certificate, access and approval notes below are historical. Do not execute the historical procedure.

## Archived planning notes

Rotation was confirmed before using shortly. STS verified shortly-deployer, account ending 5034. IAM showed only ViewOnlyAccess, no inline policies or groups. Mumbai has three visible zones and RDS returned orderable PostgreSQL db.t4g.micro options. No Mumbai ACM certificates or Route 53 zones were visible. Never paste account credentials into chat, Terraform files or Git.

## What is prepared

Terraform in infrastructure/aws pins hashicorp/aws 5.100.0. The tests use a mock provider, synthetic inputs and a plan command. Reproduce locally with terraform init -backend=false, terraform fmt -check -recursive, terraform validate and terraform test. None of these is an account plan. Bootstrap defines a one-time task for EMPTY RDS only. No continuous process should have database administrator access.

```mermaid
flowchart TB
 Users --> CF[CloudFront HTTPS]
 CF -->|OAC| S3[Private React bucket]
 CF -->|TLS and origin header| ALB
 subgraph VPC
 ALB -->|HTTP| Tasks[Public subnets A and B · restricted Fargate]
 Tasks -->|TLS| RDS[Private Single-AZ PostgreSQL]
 Tasks -->|TLS| Redis[Private single cache]
 Tasks -->|SASL over TLS| Kafka[Private EC2 broker]
 end
 Tasks -->|Outbound HTTPS| Google
```

A public IP on each task avoids NAT gateway hourly charges. Inbound application traffic is restricted to the ALB security group. The origin accepts CloudFront addresses plus a private origin header. The final ALB-to-task hop is HTTP. The database and Redis are single points of failure. Neither WAF nor paid tracing is included. The account owner excluded MSK and chose EC2 Kafka. Public task addressing and origin certificate are proposals awaiting owner approval. Do not substitute another platform automatically.

## Inputs and checks still required

1. After rotation only, check the shortly profile's caller identity, Mumbai region, account ID, owner authorization, current role, credit balance, expiry, plan restrictions, service availability, quotas and billing contact. A Free plan may prevent this architecture. Do not upgrade. Confirm supported database, cache and EC2 availability and instance sizes. See AWS_COST_ESTIMATION.md.
2. Provide secure encrypted, access-controlled state storage and locking before a live run. The repository currently defaults to local state for offline validation. Sensitive Terraform variables can still enter state. Do not write real tfvars or plans into source control.
3. Confirm ownership of a DNS hostname for the ALB origin and an ACM certificate in ap-south-1. No domain purchase is authorized. origin_host must resolve to origin_dns_target. The public frontend can use the generated distribution hostname. After it exists, set public_url to its HTTPS origin without a trailing slash. Register public_url plus /login/oauth2/code/google as the authorized Google redirect URI and add public_url to authorized JavaScript origins if used.
4. Prepare distinct database credentials, cache auth token, two RSA DER keys encoded in standard Base64, Google OAuth credentials and Safe Browsing key, visitor HMAC, and Kafka client credentials. See EC2_KAFKA.md for private bootstrap and staged permissions. service_secrets maps link, redirect, analytics to environment names and whole secret ARNs. Each needs DB_PASSWORD, REDIS_PASSWORD SPRING_KAFKA_PROPERTIES_SSL_TRUSTSTORE_CERTIFICATES and SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG. Only link receives GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET, SAFE_BROWSING_API_KEY and JWT_PRIVATE_KEY. Link and analytics receive JWT_PUBLIC_KEY. Only redirect receives ANALYTICS_VISITOR_HMAC_SECRET. Verify Kafka client binding, SASL and trust settings in a private test before rollout.
5. Obtain an owner-reviewed least-privilege deployment role. ViewOnlyAccess is insufficient. Restrict the trust policy to the approved deployer. Require project tags and ap-south-1 where supported. Allow only the required VPC, network, ALB, ECR, ECS, RDS, ElastiCache, EC2, S3, CloudFront, logs, alarms, SNS and Budgets operations for the reviewed plan. Keep global actions separate. Limit role creation and inline policies to shortly-link-execution, shortly-redirect-execution, shortly-analytics-execution and shortly-init-execution, with an owner-controlled permissions boundary. Restrict iam:PassRole to those four ARNs and iam:PassedToService = ecs-tasks.amazonaws.com. No automatic changes. The final per-action deployer policy requires the real plan and account restrictions.
6. Run a read-only real Terraform plan using the shortly profile after rotation. Verify resource counts, tags, regions, billable configuration, budget notification address, costs, secrets, egress and cleanup. Review with the owner and obtain explicit provisioning approval. Do not apply at this checkpoint.

## Only after provisioning approval

Use separate stages for budget, networking and data services, then image publication, bootstrap, application activation and frontend release. The current single root does not enforce that ordering. activate_services defaults false but other resources still bill. Confirm notifications. Bootstrap uses the link task network and the init task definition. It must finish with exit code zero before the first service start. Test RDS role creation privileges and Kafka connectivity. Do not run the initializer on a populated instance.

Use approved commit SHA tags in ECR. Activate one link, two redirect and one analytics task after database setup. Upload frontend dist with correct MIME types and short caching for index.html. Invalidate updated paths. Verify redirects, access control and consumer lag before a public demo. Jenkinsfile builds a selected component and runs offline checks only. Image push, service release, web sync and rollback automation remain pending. No cloud fault injection or substantial load until checkpoint 2.

## Live planning follow-up

The full plan stopped on missing required inputs. A separate targeted live plan with non-deployable placeholders for excluded variables read the CloudFront managed prefix list and proposed 49 additions for network and registry infrastructure only. Nothing was saved for apply. Do not apply a targeted plan. The estimate remains provisional.

The initial checks predated owner confirmation. AWS denied freetier:GetAccountPlanState, servicequotas:GetServiceQuota and secretsmanager:ListSecrets. For planning only, the owner can review planning-access.json under infrastructure/aws and add it via IAM > Users > shortly-deployer > Permissions > Add permissions > Create inline policy > JSON. Supply project-specific secret ARNs directly instead of granting account-wide secret enumeration. No secret contents are needed. The policy does not authorize deployment. Check EC2 quota L-1216C47A and quota codes L-3032A538 and L-F678F1CE. Verify the credit balance and expiration in Billing. No permissions were changed.

Without an existing domain, evaluate CloudFront VPC origins with a private ALB and an HTTP origin hop. This changes network and encryption assumptions and requires approval and eligibility checks. The current configuration requires an HTTPS origin hostname and matching regional certificate.
