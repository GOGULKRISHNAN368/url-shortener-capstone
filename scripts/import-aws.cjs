// Import only owner-created resources. The deferred Kafka inline policy is excluded.
'use strict'
const {open}=require('./prepare-aws.cjs')
const {spawnSync}=require('node:child_process')
const path=require('node:path')
const fs=require('node:fs')
const release=open()
const tf=path.join(process.env.LOCALAPPDATA,'Microsoft/WinGet/Packages/Hashicorp.Terraform_Microsoft.Winget.Source_8wekyb3d8bbwe/terraform.exe')
if(!fs.existsSync(tf))throw Error('Missing Terraform executable')
const env={...process.env,AWS_PROFILE:'shortly',AWS_DEFAULT_REGION:'ap-south-1',TF_IN_AUTOMATION:'1'}
for(const key of Object.keys(env))if(/^TF_(VAR_|CLI_ARGS|LOG)/i.test(key))delete env[key]
for(const [key,value] of Object.entries(release.vars))env['TF_VAR_'+key]=value
function run(args){
  const result=spawnSync(tf,['-chdir=infrastructure/aws',...args],{env,encoding:'utf8',stdio:'pipe',maxBuffer:16*1024*1024})
  if(result.status!==0){
    process.stderr.write((result.stderr||result.stdout||'').slice(-3000))
    process.exit(result.status||1)
  }
  return result.stdout||''
}
run(['init','-input=false','-lockfile=readonly'])
const stateResult=spawnSync(tf,['-chdir=infrastructure/aws','state','list'],{env,encoding:'utf8',stdio:'pipe'})
const state=stateResult.status===0 ? stateResult.stdout.split(String.fromCharCode(10)).map(s=>s.trim()).filter(Boolean) : []
const imports=[
  ['aws_iam_role.execution["link"]','shortly-link-execution'],
  ['aws_iam_role.execution["redirect"]','shortly-redirect-execution'],
  ['aws_iam_role.execution["analytics"]','shortly-analytics-execution'],
  ['aws_iam_role.bootstrap','shortly-init-execution'],
  ['aws_iam_role.broker','shortly-kafka'],
  ['aws_iam_instance_profile.broker','shortly-kafka'],
  ['aws_iam_role_policy.execution["link"]','shortly-link-execution:shortly-link-execution'],
  ['aws_iam_role_policy.execution["redirect"]','shortly-redirect-execution:shortly-redirect-execution'],
  ['aws_iam_role_policy.execution["analytics"]','shortly-analytics-execution:shortly-analytics-execution'],
  ['aws_iam_role_policy.bootstrap','shortly-init-execution:shortly-init-execution']
]
for(const [address,id] of imports){
  if(state.includes(address)){console.log('Already managed:',address);continue}
  run(['import','-input=false',address,id])
  console.log('Imported:',address)
}
console.log('Kafka inline policy intentionally deferred until the foundation creates its bucket and S3 endpoint.')
