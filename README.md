# Shortly

Shortly is a production-oriented URL shortening platform built as a Spring Boot microservices system with a React frontend. It supports authenticated link management, fast redirects, Redis caching, Kafka-based analytics, PostgreSQL persistence, and AWS-native deployment.

## Production environment

| Component | Value |
|---|---|
| Frontend | https://main.d35mfyjhi8emb8.amplifyapp.com |
| API entry point | https://qmfotpqr6k.execute-api.ap-south-1.amazonaws.com |
| AWS region | `ap-south-1` (Mumbai) |
| OAuth callback | `https://main.d35mfyjhi8emb8.amplifyapp.com/login/oauth2/code/google` |

The production deployment has been functionally verified for Google authentication, dashboard access, link creation, redirects, analytics, logout, CSRF protection, and secure cookie handling.

## Capabilities

- Create and manage short links through an authenticated dashboard
- Resolve short codes with HTTP 302 redirects
- Cache redirect lookups with Redis
- Publish click events through Kafka and process analytics asynchronously
- Persist application data in PostgreSQL
- Protect sessions with secure, HttpOnly cookies and CSRF validation
- Route the public frontend and API through HTTPS
- Seed and validate large datasets for performance demonstrations

## Architecture

```text
User browser
    |
    +--> AWS Amplify Hosting (React frontend)
              |
              +--> API Gateway HTTP API
                         |
                         +--> VPC Link --> internal Application Load Balancer
                                               |
                                               +--> ECS Fargate
                                                     |- link-service
                                                     |- redirect-service x4
                                                     `- analytics-service

Private platform services: PostgreSQL | Redis | EC2-hosted Kafka
```

## Repository layout

```text
Backend/                 Spring Boot microservices
  link-service/          Link creation and management
  redirect-service/      Short-code resolution and redirects
  analytics-service/     Kafka consumer and analytics projections
Frontend/                React application
gateway/                 Local Nginx gateway configuration
infrastructure/aws/      Terraform, IAM policies, tests, and deployment config
scripts/                 Release, deployment, seeding, and verification scripts
tests/                   Integration and end-to-end test assets
docs/                    Architecture, operations, and deployment documentation
docker-compose.yml       Local multi-service development environment
```

## Local development

### Prerequisites

- Java 17+
- Maven 3.9+
- Node.js 20+
- Docker Desktop with Compose
- Terraform 1.6+

### Start the local stack

```bash
docker compose up --build
```

The local stack includes PostgreSQL, Redis, Kafka, the three backend services, and the Nginx gateway. The React frontend can be started separately:

```bash
cd Frontend
npm ci
npm run dev
```

Run frontend quality checks with:

```bash
npm run lint
npm run build
```

## Configuration and secrets

Never commit credentials, OAuth client secrets, AWS keys, database passwords, or session-signing secrets. Use local `.env` files ignored by Git for development and managed secret injection for deployed services.

The frontend must receive only public configuration such as its API base path. OAuth secrets, database credentials, Kafka credentials, and the `X-Shortly-Origin` value remain server-side and must never be exposed in browser bundles or logs.

## AWS deployment workflow

The AWS configuration is managed under `infrastructure/aws` and is designed for staged, reviewable deployments:

```bash
cd infrastructure/aws
terraform init
terraform validate
terraform plan -out=tfplan
terraform show tfplan
terraform apply tfplan
```

Use the repository deployment scripts for image publishing, guarded application, ECS rollout, data seeding, and verification. Review every saved plan before applying it; destructive changes must be rejected unless explicitly approved.

The deployment uses Terraform state protection, encrypted/versioned S3 state, restricted IAM policies, private data services, and an EC2-hosted Kafka broker. The approved planning estimate was approximately `$41.14` for 96 hours, with a project ceiling of `$75`.

## Verification checklist

- Frontend loads over HTTPS
- Google login and logout complete successfully
- Link creation succeeds from the dashboard
- A valid seeded short code returns `302 Found`
- Redis redirect caching is active
- Kafka click events are consumed and reflected in analytics
- Invalid CSRF requests are rejected
- Auth and CSRF cookies use secure attributes
- PostgreSQL and Redis remain private
- ECS tasks are healthy and running the released image digests

## Operations

Useful operational references are available in:

- [`docs/SHORTLY_FINAL_AUDIT.md`](docs/SHORTLY_FINAL_AUDIT.md)
- [`infrastructure/aws`](infrastructure/aws)
- [`scripts`](scripts)

For cleanup, first stop application traffic, export any required data, and review the Terraform plan. Remove resources only with explicit approval. Temporary IAM policies should be detached and deleted by the account owner after deployment validation is complete.

## License

This repository is a capstone project and is not licensed for redistribution unless the project owner provides separate written permission.
