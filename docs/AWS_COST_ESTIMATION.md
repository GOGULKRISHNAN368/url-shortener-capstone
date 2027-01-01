# Mumbai demo planning estimate

Owner reports the Free plan, $100 credit and $0 month spend. MSK is excluded by the plan. Fargate launches, EC2 capacity and credit coverage remain unverified. Prices are USD before credits and taxes.

Public AWS Price List queried for ap-south-1. To reproduce, substitute the offer name in https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/AmazonEC2/current/ap-south-1/index.csv and match products to terms.OnDemand by SKU. Assume 96 continuous hours and 730 hours per month.

| Offer | Assumption | 96 h |
|---|---|---:|
| AmazonECS | Linux x86, four half-vCPU tasks at 0.04256/vCPU-h and 5 GiB total at 0.004655/GiB-h | 10.41 |
| EC2 Kafka | Linux t3.small 96 × $0.0224 plus encrypted 30 GB gp3 × $0.0912 × 96/730 | 2.51 |
| AWSELB | Application LB at 0.0239/h and one LCU at 0.008/h | 3.06 |
| AmazonVPC | 4 task and 2 ALB public IPv4 addresses at 0.005/h | 2.88 |
| AmazonRDS | PostgreSQL Single-AZ db.t4g.micro at 0.021/h plus 20 GB gp3 at 0.131/GB-month | 2.36 |
| AmazonElastiCache | Redis cache.t4g.micro at 0.020/h | 1.92 |

Core subtotal $23.14, about $0.241/h. EC2 SKU QYQXSB5RHTECU8TP and gp3 SKU D7RMW443YWTMZ4V5 were checked against the Mumbai price file. Only the broker line was repriced. Standard CPU credits prevent unlimited-mode charges but may throttle sustained workloads. No additional public IP or NAT. The S3 gateway endpoint has no hourly charge.

Low-volume scenario adds about $2.22. Assume 2 GB AmazonCloudWatch ingestion at $0.67/GB and 2 GB retained seven days at $0.03/GB-month, three standard alarms at $0.10/month, 15 AWSSecretsManager secrets at $0.40/month plus 1,000 requests at $0.000005, 2 GB AmazonECR at $0.10/GB-month, 2 GB AmazonS3 including broker bundle at $0.025/GB-month and 100 tier-one requests at $0.000005. Round up to $3.

Reserve a further $15 for transfer including cross-AZ traffic, CloudFront requests and egress, backups, retained snapshots, rolling task overlap, DNS, logs and CPU bursts. This allowance is a planning choice, not a measured price or cap. Scenario total $41.14 with that reserve. The former $48.36 estimate falls by $7.22. No NAT gateway, WAF, hosted build service or new domain included. Replace allowances with expected traffic and current SKU quotes before approval. Confirm billing minimums, tax and credit exclusions, account-level free allowances, broker and database version support, origin certificate availability and backup retention. Neither pricing nor budget alerts guarantee a spending limit.

Stopping containers leaves ALB, addresses, database, cache, broker, volumes, keys, backups, images, objects and logs potentially billable. Review gross account costs daily and after cleanup until delayed charges settle.

## Checkpoint reconciliation

Rechecked Mumbai Fargate, ALB, public IPs, RDS, Redis, CloudWatch, Secrets Manager, S3 and ECR rates against the public AWS Price List. EC2 and gp3 use the prior verified SKUs above. Core $23.1391 plus $2.2207 supporting services gives $25.36 before rounding and variable use. The support allowance remains $3.

Within the $15 reserve, model 100,000 Indian HTTPS viewer requests at $0.0000012 each, 10 GB viewer transfer at $0.109/GB and 1 GB outbound to origin at $0.16/GB. Gross CloudFront $1.37 before allowances. Source https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/AmazonCloudFront/current/index.json (IN-Requests-Tier2-HTTPS, IN-DataTransfer-Out-Bytes and IN-DataTransfer-Out-OBytes). Allocate up to $2 for cross-zone and other transfer, $2 for backups and short snapshot retention, $2 for overlap, DNS and CPU bursts and $7.63 for uncertainty. These allocations are planning reserves, not metered quotes. Local Jenkins adds no AWS build hours. No new paid certificate, WAF, NAT or paid support assumed. State storage, notifications, extra requests and residual charges must fit the reserve.

Total $41.14 for 96 hours including the reserve, about $0.429/h or $10.29/day. Headroom to $75 is $33.86. Estimated remaining credits $58.86 only if fully covered. Reprice for actual traffic, any service substitutions or prolonged retention. Check costs at 24, 48, 72 and 96 hours. Cleanup requires separate approval.
