# Shortly owner setup from an AWS Console session

For the current account-verification state, use the manual Console procedure in [AWS_MANUAL_OWNER_SETUP.md](AWS_MANUAL_OWNER_SETUP.md). CloudShell and IAM Identity Center are optional and unavailable access paths do not block the manual procedure.

This workflow uses the account owner's existing Console session and AWS CloudShell. It does not require IAM Identity Center, root access keys or an administrator policy. It keeps role creation and role-policy writes with the owner. The deployment user remains `shortly-deployer`.

The owner should open CloudShell from the AWS Console in `ap-south-1`. CloudShell uses temporary credentials from that Console session. Verify the account before any write:

```bash
aws sts get-caller-identity
aws configure get region || true
export AWS_DEFAULT_REGION=ap-south-1
```

The account must be `426527705034`. If the Console session is a normal IAM user, it needs the scoped statements in [owner.json](../infrastructure/aws/iam/owner.json). The owner may add those statements as an inline policy to a temporary owner-only IAM user or role, then remove that assignment after setup. Do not attach them to `shortly-deployer`.

## Files in CloudShell

Upload the repository files through the CloudShell Actions menu, or clone the already approved local source from the project repository. The following files are required:

```text
infrastructure/aws/iam/owner.json
infrastructure/aws/iam/release-access.json
infrastructure/aws/iam/state-bucket.json
scripts/owner-aws.cjs
infrastructure/aws/backend.tf
```

Run from the repository root:

```bash
node scripts/owner-aws.cjs check --owner-only
node scripts/owner-aws.cjs bootstrap --owner-only
```

`bootstrap` creates the dedicated S3 bucket, enables all public-access blocks, enables AES-256 encryption, enables versioning and installs the restricted bucket policy. It creates only missing service-linked roles. It refuses a bucket with a different policy or a nonempty unrecognized bucket.

The bucket is named `shortly-tfstate-426527705034-ap-south-1`. The policy allows `shortly-deployer` to list the bucket and read or write only `demo/terraform.tfstate` and its `.tflock` object. The owner session can upload the initial owner-stage state through an account-scoped resource grant, while the owner IAM policy limits that session to the same two objects. It denies state-object deletion, permits lockfile deletion for Terraform locking and requires TLS. S3 backend native locking is enabled by `use_lockfile = true` in [backend.tf](../infrastructure/aws/backend.tf). Terraform documents that native locking requires GetObject, PutObject and DeleteObject on the lockfile, and recommends versioning for recovery.

After enabling versioning for the first time, wait 15 minutes before state writes:

```bash
sleep 900
node scripts/owner-aws.cjs verify-state --owner-only
```

## Five execution roles

The owner creates these five roles with the exact trust principals below. The trust policy is restricted to the named AWS service and contains no user, account or wildcard principal.

| Role | Trust principal | Required inline policy |
| --- | --- | --- |
| `shortly-link-execution` | `ecs-tasks.amazonaws.com` | `shortly-link-execution` |
| `shortly-redirect-execution` | `ecs-tasks.amazonaws.com` | `shortly-redirect-execution` |
| `shortly-analytics-execution` | `ecs-tasks.amazonaws.com` | `shortly-analytics-execution` |
| `shortly-init-execution` | `ecs-tasks.amazonaws.com` | `shortly-init-execution` |
| `shortly-kafka` | `ec2.amazonaws.com` | `shortly-bundle-read` |

The reliable path is to let Terraform render and create the role policies because their resource ARNs include the generated ECR, log, secret, database and S3 endpoint identifiers. From CloudShell, install the approved Terraform binary if it is not present, then run the owner role stage without a named profile. Ambient CloudShell credentials are used when `role_profile` is unset:

```bash
terraform -chdir=infrastructure/aws init -backend=false -input=false -lockfile=readonly
export TF_VAR_activate_services=false
node scripts/owner-aws.cjs roles --owner-only
```

Review the live plan before each `yes`. The role stage may create prerequisite resources referenced by those policies, including the database secret. This is within the approved deployment scope. The script uploads its resulting state to the protected S3 backend so the deployer does not recreate those resources. The script stops on account mismatch, policy mismatch, state mismatch or unexpected failures.

For a manual console-only role creation, choose IAM → Roles → Create role → Custom trust policy and paste one of these exact trust documents, changing only the service value as shown:

```json
{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"Service":"ecs-tasks.amazonaws.com"},"Action":"sts:AssumeRole"}]}
```

Use this trust document for `shortly-link-execution`, `shortly-redirect-execution`, `shortly-analytics-execution` and `shortly-init-execution`. Use the same document with `ec2.amazonaws.com` for `shortly-kafka`. Do not attach broad managed policies. The inline policy JSON should be generated by the Terraform role stage and reviewed before attaching it to the matching role.

## Kafka instance profile

The owner creates an EC2 instance profile named `shortly-kafka`, adds only the `shortly-kafka` role and applies the `Project=Shortly` and `Environment=demo` tags. CloudShell equivalent:

```bash
aws iam create-instance-profile --instance-profile-name shortly-kafka --tags Key=Project,Value=Shortly Key=Environment,Value=demo
aws iam add-role-to-instance-profile --instance-profile-name shortly-kafka --role-name shortly-kafka
```

If the profile or role already exists, inspect it and stop on a different trust policy or role association. The Terraform resource import identifier is `shortly-kafka`.

## Importing owner-created resources

Use imports only after the owner confirms the live names and policies. First initialize Terraform against the S3 backend with the deployment profile. Then import the five roles, the three ECS execution policies, the init policy, the Kafka policy and the instance profile:

```powershell
$env:AWS_PROFILE = "shortly"
$env:AWS_DEFAULT_REGION = "ap-south-1"
terraform -chdir=infrastructure/aws init -input=false -lockfile=readonly
terraform -chdir=infrastructure/aws import 'aws_iam_role.execution["link"]' shortly-link-execution
terraform -chdir=infrastructure/aws import 'aws_iam_role.execution["redirect"]' shortly-redirect-execution
terraform -chdir=infrastructure/aws import 'aws_iam_role.execution["analytics"]' shortly-analytics-execution
terraform -chdir=infrastructure/aws import aws_iam_role.bootstrap shortly-init-execution
terraform -chdir=infrastructure/aws import aws_iam_role.broker shortly-kafka
terraform -chdir=infrastructure/aws import aws_iam_instance_profile.broker shortly-kafka
terraform -chdir=infrastructure/aws import 'aws_iam_role_policy.execution["link"]' shortly-link-execution/shortly-link-execution
terraform -chdir=infrastructure/aws import 'aws_iam_role_policy.execution["redirect"]' shortly-redirect-execution/shortly-redirect-execution
terraform -chdir=infrastructure/aws import 'aws_iam_role_policy.execution["analytics"]' shortly-analytics-execution/shortly-analytics-execution
terraform -chdir=infrastructure/aws import aws_iam_role_policy.bootstrap shortly-init-execution/shortly-init-execution
terraform -chdir=infrastructure/aws import aws_iam_role_policy.broker shortly-kafka/shortly-bundle-read
```

Run `terraform plan` and stop if it proposes replacement or deletion. The owner-created policy documents must match the Terraform documents exactly. The import commands do not disclose secret values.

## Continue with shortly-deployer

After the owner confirms the state bucket, roles, instance profile and service-linked roles, use the existing profile:

```powershell
$env:AWS_PROFILE = "shortly"
$env:AWS_DEFAULT_REGION = "ap-south-1"
node scripts/owner-aws.cjs verify-state
node scripts/owner-aws.cjs verify-roles
terraform -chdir=infrastructure/aws plan -input=false -lock-timeout=2m
```

Then follow the existing staged release. Foundation remains with ECS at zero and Kafka disabled. Upload the encrypted broker bundle, publish the reviewed image digests, deliver the 14 secret values through Secrets Manager, bootstrap the empty database, verify the private Kafka broker, then activate the four ECS tasks. Seed and verify 600,000 records only after health checks pass. The public URL is the generated CloudFront HTTPS domain.
