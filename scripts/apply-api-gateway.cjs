// Apply only the approved public API Gateway entry point. CloudFront is excluded.
'use strict'
const { open, dir } = require('./prepare-aws.cjs')
const { spawnSync } = require('node:child_process')
const path = require('node:path')
const fs = require('node:fs')

const release = open()
const tf = path.join(process.env.LOCALAPPDATA, 'Microsoft/WinGet/Packages/Hashicorp.Terraform_Microsoft.Winget.Source_8wekyb3d8bbwe/terraform.exe')
if (!fs.existsSync(tf)) throw Error('Missing Terraform executable')

const env = { ...process.env, AWS_PROFILE: 'shortly', AWS_DEFAULT_REGION: 'ap-south-1', TF_IN_AUTOMATION: '1' }
for (const [key, value] of Object.entries(release.vars)) env['TF_VAR_' + key] = value
if (process.env.SHORTLY_VERCEL_ORIGIN) env.TF_VAR_vercel_origin = process.env.SHORTLY_VERCEL_ORIGIN
else delete env.TF_VAR_vercel_origin

const targets = [
  'aws_security_group.api_gateway_vpc_link',
  'aws_vpc_security_group_egress_rule.api_gateway_to_alb',
  'aws_vpc_security_group_ingress_rule.alb_from_api_gateway',
  'aws_apigatewayv2_vpc_link.shortly',
  'aws_apigatewayv2_api.shortly',
  'aws_apigatewayv2_integration.shortly',
  'aws_apigatewayv2_route.shortly',
  'aws_apigatewayv2_route.root',
  'aws_apigatewayv2_stage.default'
]
const plan = path.join(dir, 'api-gateway.tfplan')
function run(args, stdio = 'pipe') {
  const result = spawnSync(tf, ['-chdir=infrastructure/aws', ...args], { env, encoding: 'utf8', stdio, maxBuffer: 64 * 1024 * 1024 })
  if (result.status !== 0) {
    process.stderr.write(result.stderr || result.stdout || '')
    process.exit(result.status || 1)
  }
  return result.stdout || ''
}

run(['plan', '-input=false', '-no-color', '-lock-timeout=2m', '-out=' + plan, ...targets.map(target => '-target=' + target)])
const shown = spawnSync(tf, ['-chdir=infrastructure/aws', 'show', '-json', plan], { env, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 })
if (shown.status !== 0) throw Error(shown.stderr)
const changes = JSON.parse(shown.stdout).resource_changes || []
const bad = changes.filter(resource => {
  const actions = resource.change?.actions || []
  return actions.includes('delete') || (actions.includes('create') && actions.includes('delete'))
})
if (bad.length) {
  for (const resource of bad) console.error('Guard rejected', resource.address, resource.change.actions.join(','))
  process.exit(2)
}
console.log(changes.length, 'planned resources, no deletes or replacements')
if (process.argv.includes('--plan-only')) process.exit(0)
run(['apply', '-input=false', plan], 'inherit')
