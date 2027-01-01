'use strict'
const { execFileSync } = require('node:child_process')
const { gzipSync } = require('node:zlib')
const cluster = 'shortly-cluster'
const network = 'awsvpcConfiguration={subnets=[subnet-00eb6dd2facdcd370,subnet-00be2fc4958b7fba4],securityGroups=[sg-091b4817203a327c4],assignPublicIp=ENABLED}'
function aws(...args) {
  return JSON.parse(execFileSync('aws', [...args, '--profile', 'shortly', '--region', 'ap-south-1', '--output', 'json', '--no-cli-pager'], { encoding: 'utf8' }))
}
function override(script) {
  // The pinned task already supplies sh -ec. Repeating it silently ignores the script.
  const body = gzipSync(script.replaceAll('\r\n', '\n')).toString('base64')
  const command = `wget -q -O /tmp/rds.pem https://truststore.pki.rds.amazonaws.com/ap-south-1/ap-south-1-bundle.pem
echo 'ca4a9dc14e06c3f84274eff3ffed0e5d4d3463141593e1159eb4a0904df6cd74  /tmp/rds.pem' | sha256sum -c -
echo ${body} | base64 -d | gzip -d > /tmp/check.sh
test -s /tmp/check.sh
exec sh -eu /tmp/check.sh`
  return { containerOverrides: [{ name: 'init', command: [command] }] }
}
function run(script) {
  const overrides = JSON.stringify(override(script))
  if (overrides.length > 8192) throw Error('ECS override too long')
  const result = aws('ecs', 'run-task', '--cluster', cluster, '--task-definition', 'shortly-db-init:1',
    '--launch-type', 'FARGATE', '--network-configuration', network, '--overrides', overrides)
  const arn = result.tasks?.[0]?.taskArn
  if (!arn || result.failures?.length) throw Error(JSON.stringify(result.failures))
  console.log('DB task', arn.split('/').pop())
  for (let i = 0; i < 120; i++) {
    Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, 5000)
    const task = aws('ecs', 'describe-tasks', '--cluster', cluster, '--tasks', arn).tasks[0]
    const code = task.containers.find(c => c.name === 'init')?.exitCode
    if (code != null) return code
    if (task.lastStatus === 'STOPPED') throw Error(task.stopCode)
  }
  throw Error('Task status unknown, inspect before retrying')
}
module.exports = { run, override }
