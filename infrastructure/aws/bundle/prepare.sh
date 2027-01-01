#!/bin/bash
set -euo pipefail
umask 077
mode=${1:-test}
case $mode in
  test) ip=127.0.0.1; mkdir /out ;;
  package) ip=10.0.2.10; test -d /out; test -z "$(ls -A /out)" ;;
  *) exit 2 ;;
esac
mkdir /stage
cd /stage
export STOREPASS=$(openssl rand -hex 32)
keytool -genkeypair -alias broker -keystore server.p12 -storetype PKCS12 -storepass:env STOREPASS \
  -keyalg RSA -keysize 3072 -validity 30 -dname CN=shortly-kafka -ext SAN=IP:$ip
keytool -exportcert -alias broker -keystore server.p12 -storepass:env STOREPASS -rfc -file /out/broker.pem
printf 'ssl.keystore.password=%s\nssl.key.password=%s\n' "$STOREPASS" "$STOREPASS" > credentials.properties
login=org.apache.kafka.common.security.plain.PlainLoginModule
printf 'listener.name.client.plain.sasl.jaas.config=%s required' "$login" >> credentials.properties
for app in link redirect analytics; do
  password=$(openssl rand -hex 32)
  printf ' user_%s="%s"' "$app" "$password" >> credentials.properties
  printf '%s required username="%s" password="%s";' "$login" "$app" "$password" > "/out/$app.jaas"
done
printf ';\n' >> credentials.properties
cp -a /opt/kafka kafka
cp -a "$JAVA_HOME" jdk
tar czf /out/broker.tgz credentials.properties server.p12 kafka jdk
cd /out
sha256sum broker.tgz
if [[ $mode == package ]]; then exit 0; fi
# Exercise the rendered host setup except S3 transport and systemd in a networkless container.
sha=$(sha256sum broker.tgz | cut -d' ' -f1)
sed -e '/^for i in /,/^done$/c cp /out/broker.tgz broker.tgz' \
    -e 's/${ip}/127.0.0.1/g' -e "s/\${sha}/$sha/g" -e '/^cat > \/etc\/systemd/,$d' /template > /setup
bash /setup
cd /opt/shortly
export JAVA_HOME=/opt/shortly/jdk KAFKA_HEAP_OPTS="-Xms256m -Xmx512m"
runuser -u kafka -- env JAVA_HOME="$JAVA_HOME" KAFKA_HEAP_OPTS="$KAFKA_HEAP_OPTS" kafka/bin/kafka-server-start.sh server.properties >/tmp/server.log 2>&1 &
for i in {1..45}; do
  if grep -q 'Kafka Server started' /tmp/server.log; then break; fi
  if ! kill -0 $! 2>/dev/null; then grep -E 'ERROR|Exception' /tmp/server.log | cut -c1-150 | tail -4; exit 1; fi
  sleep 1
done
for app in analytics link redirect; do
  printf 'security.protocol=SASL_SSL\nsasl.mechanism=PLAIN\nssl.truststore.type=PEM\nssl.truststore.location=/out/broker.pem\nsasl.jaas.config=%s\n' "$(cat /out/$app.jaas)" > /tmp/client
  args=(--bootstrap-server 127.0.0.1:9096 --command-config /tmp/client)
  if [[ $app == analytics ]]; then
    kafka/bin/kafka-topics.sh "${args[@]}" --create --topic shortly-click-events --partitions 3 --replication-factor 1
  fi
  kafka/bin/kafka-topics.sh "${args[@]}" --list | grep -qx shortly-click-events
  echo "$app TLS and SASL passed"
done
