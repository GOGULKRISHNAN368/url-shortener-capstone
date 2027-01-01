'use strict'
const { execFileSync } = require('node:child_process')
const profile = process.env.AWS_PROFILE || 'shortly'
const region = process.env.AWS_DEFAULT_REGION || 'ap-south-1'
const image = process.argv[2]
if (!image) throw new Error('Usage: node scripts/register-redirect-image.cjs <image-uri>')
const aws = args => execFileSync('aws', [...args, '--profile', profile, '--region', region], { encoding: 'utf8' })
const live = JSON.parse(aws(['ecs', 'describe-services', '--cluster', 'shortly-cluster', '--services', 'shortly-redirect-service'])).services[0]
if (live.deployments.length !== 1 || live.deployments[0].rolloutState !== 'COMPLETED') throw Error('Deployment in progress')
const described = JSON.parse(aws(['ecs', 'describe-task-definition', '--task-definition', live.taskDefinition, '--include', 'TAGS']))
const source = described.taskDefinition
source.tags = described.tags || [
  { key: 'Project', value: 'Shortly' },
  { key: 'Environment', value: 'demo' },
  { key: 'ManagedBy', value: 'Terraform' },
  { key: 'Purpose', value: 'Capstone' }
]
for (const key of ['taskDefinitionArn', 'revision', 'status', 'requiresAttributes', 'compatibilities', 'registeredAt', 'registeredBy']) delete source[key]
const container = source.containerDefinitions.find(c => c.name === 'redirect')
const repository = container.image.split(/[:@]/)[0]
if (!image.startsWith(repository+'@sha256:') || !/@sha256:[a-f0-9]{64}$/.test(image)) throw Error('Expected a pinned redirect image')
container.image = image
const registered = JSON.parse(aws(['ecs', 'register-task-definition', '--cli-input-json', JSON.stringify(source)]))
console.log(registered.taskDefinition.taskDefinitionArn)
