# Shortly owner handoff

Use account 426527705034 in ap-south-1. The six deployer policies have been verified. Provisioning approval covers the demo for 96 hours, with an estimate of $41.14 and a target below $75. No upgrade or teardown is authorized.

The owner workflow is documented in [AWS_OWNER_CONSOLE_RUNBOOK.md](../../docs/AWS_OWNER_CONSOLE_RUNBOOK.md). It uses the account owner's existing AWS Console session through CloudShell and does not require IAM Identity Center. The owner may use an existing short-lived owner role or an owner-only IAM user with the scoped statements in [owner.json](owner.json). No root access keys or unrestricted administrator credentials are required.

The runbook covers the release policy check, the state bucket, native S3 locking, five execution roles, the Kafka instance profile, service-linked roles, safe imports and the handoff to shortly-deployer. Keep [owner.json](owner.json) with the owner. Never attach it to the deployer unless the owner deliberately grants the scoped policy for a temporary, supervised Terraform role stage and removes it immediately afterward.
