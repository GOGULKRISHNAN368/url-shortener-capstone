# Private broker package

From the repository root, build and exercise a disposable broker. No AWS access is needed. Have apache/kafka:4.0.0 and eclipse-temurin:21-jre locally available. Review image provenance and pin approved digests before release.

```powershell
docker build --network none -t shortly-bundle:test infrastructure/aws/bundle
$template = (Resolve-Path infrastructure/aws/broker.sh.tftpl).Path
docker run --rm --hostname localhost --network none --mount "type=bind,src=$template,dst=/template,readonly" shortly-bundle:test
```

The test creates ephemeral credentials, builds an archive, checks its digest, formats KRaft storage, starts Kafka as the dedicated user, creates a three-partition topic and lists it using every identity. It replaces the S3 download with a local copy and the private address with loopback. The host systemd unit and EC2 networking remain untested. A networkless test run passed with hostname resolution warnings from Log4j. Production relies on Amazon Linux 2023 standard with AWS CLI, tar, runuser and VPC DNS. The private subnet uses the VPC main route table, which has a gateway endpoint route to regional S3. No NAT, package download or public broker address is needed.

For release only, bind an empty, access-restricted encrypted directory OUTSIDE the repository and OneDrive to /out and run the same image with argument package. The image writes broker.tgz, broker.pem and three private JAAS files there. Never commit them or print their contents. The certificate has IP SAN 10.0.2.10, valid for 30 days. Upload only broker.tgz to the approved broker bucket with SSE-S3. Store the printed release digest in kafka_bundle_sha256 and put PEM and per-service JAAS values in the approved Secrets Manager entries. Do not reuse a test digest. Replacing the package changes user data and may replace the broker disk. Confirm backups and obtain approval first.
