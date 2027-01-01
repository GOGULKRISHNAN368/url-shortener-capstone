# Shortly manual AWS owner setup

Use the account owner's existing AWS Console session. CloudShell and IAM Identity Center are optional. The account is 426527705034, region ap-south-1, and deployment user shortly-deployer.

Do not use root access keys or upgrade the account. If the Console reports that the account is not authorized to create resources, stop and report that error.

## Five execution roles

Open IAM, Roles, Create role, Custom trust policy. Create these four roles with this exact trust policy:

~~~json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Principal": { "Service": "ecs-tasks.amazonaws.com" },
      "Action": "sts:AssumeRole"
    }
  ]
}
~~~

Role names:

~~~text
shortly-link-execution
shortly-redirect-execution
shortly-analytics-execution
shortly-init-execution
~~~

Create shortly-kafka with the same document, changing the service principal to ec2.amazonaws.com.

Add no AWS managed policies. Add an inline policy named shortly-link-execution to the link role:

~~~json
{
  "Version": "2012-10-17",
  "Statement": [
    { "Effect": "Allow", "Action": "ecr:GetAuthorizationToken", "Resource": "*" },
    { "Effect": "Allow", "Action": ["ecr:BatchCheckLayerAvailability", "ecr:GetDownloadUrlForLayer", "ecr:BatchGetImage"], "Resource": "arn:aws:ecr:ap-south-1:426527705034:repository/shortly/link-service" },
    { "Effect": "Allow", "Action": ["logs:CreateLogStream", "logs:PutLogEvents"], "Resource": "arn:aws:logs:ap-south-1:426527705034:log-group:/shortly/link:*" },
    { "Effect": "Allow", "Action": "secretsmanager:GetSecretValue", "Resource": "arn:aws:secretsmanager:ap-south-1:426527705034:secret:shortly/demo/*" }
  ]
}
~~~

Create the redirect and analytics policies by changing only the ECR and log resources:

~~~text
redirect ECR arn:aws:ecr:ap-south-1:426527705034:repository/shortly/redirect-service
redirect logs arn:aws:logs:ap-south-1:426527705034:log-group:/shortly/redirect:*
analytics ECR arn:aws:ecr:ap-south-1:426527705034:repository/shortly/analytics-service
analytics logs arn:aws:logs:ap-south-1:426527705034:log-group:/shortly/analytics:*
~~~

Use inline policy names shortly-redirect-execution and shortly-analytics-execution.

Add this inline policy named shortly-init-execution to shortly-init-execution:

~~~json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "secretsmanager:GetSecretValue",
      "Resource": [
        "arn:aws:secretsmanager:ap-south-1:426527705034:secret:shortly/demo/*",
        "arn:aws:secretsmanager:ap-south-1:426527705034:secret:rds!db-*"
      ]
    }
  ]
}
~~~

For shortly-kafka, create the role and profile first. Add this inline policy named shortly-bundle-read after the Terraform foundation creates the broker bucket and S3 endpoint. Replace both values only with real Terraform outputs:

~~~json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "s3:GetObject",
      "Resource": "arn:aws:s3:::REPLACE_BROKER_BUCKET/broker.tgz",
      "Condition": { "StringEquals": { "aws:SourceVpce": "REPLACE_S3_VPC_ENDPOINT_ID" } }
    }
  ]
}
~~~

## Kafka instance profile

In IAM, confirm shortly-kafka trusts ec2.amazonaws.com. Create an EC2 instance profile named shortly-kafka and add only the shortly-kafka role. Add tags Project=Shortly and Environment=demo.

## Service-linked roles

In IAM, Roles, Create role, AWS service, create the service-linked role for each service if absent:

~~~text
Amazon Elastic Container Service
Elastic Load Balancing
Amazon RDS
Amazon ElastiCache
CloudFront VPC Origins
~~~

Choose the service-linked role option. Do not create normal service roles or edit AWS-managed service-linked policies. CloudFront VPC Origins uses vpcorigin.cloudfront.amazonaws.com and may create its role automatically when the VPC origin is created.

## Secure Terraform state

In S3, create bucket shortly-tfstate-426527705034-ap-south-1 in ap-south-1. Select Bucket owner enforced, block all public access, enable versioning and default SSE-S3 AES-256 encryption. In Permissions, paste the complete policy from infrastructure/aws/iam/state-bucket.json.

That policy requires TLS, denies deletion of the state object, permits shortly-deployer to access only demo/terraform.tfstate and demo/terraform.tfstate.tflock, and permits lockfile deletion. The owner policy permits the initial state upload only to those same two objects. Terraform native locking is already enabled with use_lockfile=true in infrastructure/aws/backend.tf.

## Verify with shortly

~~~powershell
$env:AWS_PROFILE = "shortly"
$env:AWS_DEFAULT_REGION = "ap-south-1"
aws sts get-caller-identity
aws iam get-role --role-name shortly-link-execution
aws iam get-role --role-name shortly-redirect-execution
aws iam get-role --role-name shortly-analytics-execution
aws iam get-role --role-name shortly-init-execution
aws iam get-role --role-name shortly-kafka
aws iam get-instance-profile --instance-profile-name shortly-kafka
aws s3api get-bucket-versioning --bucket shortly-tfstate-426527705034-ap-south-1
aws s3api get-bucket-encryption --bucket shortly-tfstate-426527705034-ap-south-1
aws s3api get-public-access-block --bucket shortly-tfstate-426527705034-ap-south-1
~~~

Expected account ID is 426527705034, versioning is Enabled, encryption is AES256 and all four public-access flags are true.

## Terraform imports

~~~powershell
terraform -chdir=infrastructure/aws init -input=false -lockfile=readonly
terraform -chdir=infrastructure/aws import 'aws_iam_role.execution["link"]' shortly-link-execution
terraform -chdir=infrastructure/aws import 'aws_iam_role.execution["redirect"]' shortly-redirect-execution
terraform -chdir=infrastructure/aws import 'aws_iam_role.execution["analytics"]' shortly-analytics-execution
terraform -chdir=infrastructure/aws import aws_iam_role.bootstrap shortly-init-execution
terraform -chdir=infrastructure/aws import aws_iam_role.broker shortly-kafka
terraform -chdir=infrastructure/aws import aws_iam_instance_profile.broker shortly-kafka
terraform -chdir=infrastructure/aws import 'aws_iam_role_policy.execution["link"]' shortly-link-execution:shortly-link-execution
terraform -chdir=infrastructure/aws import 'aws_iam_role_policy.execution["redirect"]' shortly-redirect-execution:shortly-redirect-execution
terraform -chdir=infrastructure/aws import 'aws_iam_role_policy.execution["analytics"]' shortly-analytics-execution:shortly-analytics-execution
terraform -chdir=infrastructure/aws import aws_iam_role_policy.bootstrap shortly-init-execution:shortly-init-execution
~~~

Run node scripts/owner-aws.cjs verify-state and node scripts/owner-aws.cjs verify-roles, then run terraform plan. Stop on any replacement or deletion.

After the foundation creates the broker bucket and S3 VPC endpoint, attach the deferred shortly-bundle-read policy with the real bucket and endpoint values. Then import it:

~~~powershell
terraform -chdir=infrastructure/aws import aws_iam_role_policy.broker shortly-kafka:shortly-bundle-read
~~~
