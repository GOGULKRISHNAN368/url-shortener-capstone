'use strict'
const assert = require('node:assert/strict')
const { spawnSync } = require('node:child_process')
const fs = require('node:fs')
const { script } = require('./seed-aws.cjs')
const { override } = require('./shortly-db-task.cjs')
const { command } = override(script).containerOverrides[0]
assert.equal(command.length, 1)
const payload = command[0].match(/echo ([A-Za-z0-9+/=]+) \| base64/)[1]
assert.equal(require('node:zlib').gunzipSync(Buffer.from(payload,'base64')).toString(),script)
const migrations = service => {
  const path = 'Backend/' + service + '-service/src/main/resources/db/migration'
  return fs.readdirSync(path).filter(f => /^V\d+__.*\.sql$/.test(f)).sort((a,b) =>
    parseInt(a.slice(1))-parseInt(b.slice(1))).map(f=>fs.readFileSync(path+'/'+f,'utf8')).join('\n')
}
const input = `set -eu
export PGDATA=/tmp/shortly-test PGHOST=/tmp PGUSER=postgres
initdb -A trust >/dev/null
pg_ctl -o "-k /tmp -c listen_addresses='' -c shared_buffers=64MB" -w start >/dev/null
export LINK_PASSWORD=local ANALYTICS_PASSWORD=local READER_PASSWORD=local
psql -Xq -v ON_ERROR_STOP=1 -d postgres <<'SQL'
${fs.readFileSync('scripts/init-db.sql','utf8')}
SET ROLE link_app;
${migrations('link')}
\\connect shortly_analytics
SET ROLE analytics_app;
${migrations('analytics')}
SQL
set +e
sh -ec sh -ec 'exit 71' </dev/null
[ "$?" = 0 ] || exit 90
sh -ec 'exit 71'
[ "$?" = 71 ] || exit 91
echo ${payload} | base64 -d | gzip -d | sh -eu
rc=$?
[ "$rc" = 71 ] || exit 92
echo "Local PostgreSQL seed and fresh reader checks passed"`
const test = spawnSync('docker',['run','--rm','--network','none','-i','--user','postgres','--entrypoint','sh',
  'public.ecr.aws/docker/library/postgres:17-alpine'],{input:input.replaceAll('\r\n','\n'),stdio:['pipe','inherit','inherit']})
process.exitCode = test.status ?? 1
