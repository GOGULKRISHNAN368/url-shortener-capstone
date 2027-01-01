'use strict'
const { execFileSync } = require('node:child_process')
const { session } = require('./check-redirect-db.cjs')
const cluster = 'shortly-cluster'
const digest = 'sha256:8ca5979180518b6651e9b722e610a1d68f41472e8c33de49ea7d6f92706a4e3f'
const aws = (...args) => JSON.parse(execFileSync('aws', [...args, '--profile', 'shortly', '--region', 'ap-south-1', '--output', 'json', '--no-cli-pager'], {encoding:'utf8'}))
const arn = 'shortly-db-init:2'
const { taskDefinition: src } = aws('ecs','describe-task-definition','--task-definition',arn)
const net = aws('ecs','describe-services','--cluster',cluster,'--services','shortly-redirect-service').services[0].networkConfiguration
const app = src.containerDefinitions[0]
if (app.name !== 'redirect' || !app.image.endsWith('@'+digest) || app.entryPoint.join(' ') !== 'sh -ec') throw Error('Unexpected probe image or entrypoint')
// Run the existing Spring application on loopback. Its repository supplies the JDBC bind.
// Fail connection setup if any of the same read-only session checks differ from psql.
const probe = `check=$(cat <<'SQL'
SELECT 1 / CASE WHEN (${session}) = 71 THEN 1 ELSE 0 END
SQL
)
timeout 110 java -XX:ActiveProcessorCount=2 -jar /app.jar --server.address=127.0.0.1 --spring.datasource.hikari.connection-init-sql="$check" --app.link-cache.enabled=false >/tmp/boot.log 2>&1 &
pid=$!
for i in $(seq 1 80); do
  kill -0 "$pid" 2>/dev/null || exit 67
  if grep -q 'Started UrlShortenerApplication' /tmp/boot.log; then
    status=$(curl -sSI -o /dev/null -w '%{http_code}' --max-time 12 http://127.0.0.1:8082/r/Fresh302)
    grep -q 'redirect-db-runtime url_shortener|redirect_reader|redirect_access|redirect_access|10.0.2.106|5432' /tmp/boot.log || exit 61
    if [ "$status" = 302 ]; then
      grep -q 'redirect-db-lookup code=Fresh302 found=true id=2000600002 ' /tmp/boot.log || exit 68
      grep -q 'redirect-db-visible-rows=.* matching-rows=1' /tmp/boot.log || exit 69
      exit 82
    fi
    grep -q 'redirect-db-lookup code=Fresh302 found=false' /tmp/boot.log || exit 62
    grep -q 'redirect-db-visible-rows=0 matching-rows=0' /tmp/boot.log || exit 63
    [ "$status" = 404 ] || exit 65
    exit 81
  fi
  sleep 1
done
exit 66`
const override = {containerOverrides:[{name:'redirect',command:[probe]}]}
const task = aws('ecs','run-task','--cluster',cluster,'--task-definition',arn,'--launch-type','FARGATE','--network-configuration',JSON.stringify(net),'--overrides',JSON.stringify(override))
if (!task.tasks?.length) throw Error(JSON.stringify(task.failures))
console.log(arn, task.tasks[0].taskArn)
for (let i=0; i<45; i++) {
  Atomics.wait(new Int32Array(new SharedArrayBuffer(4)),0,0,5000)
  const t = aws('ecs','describe-tasks','--cluster',cluster,'--tasks',task.tasks[0].taskArn).tasks[0]
  const code = t.containers[0].exitCode
  if (code == null && t.lastStatus !== 'STOPPED') continue
  if (![81,82].includes(code) || t.containers[0].imageDigest !== digest) throw Error('JDBC check failed: '+code)
  console.log('JDBC probe', code, code === 82 ? 'Fresh302 visible, HTTP 302' : 'Empty view, HTTP 404')
  process.exit(0)
}
throw Error('JDBC check timed out')
