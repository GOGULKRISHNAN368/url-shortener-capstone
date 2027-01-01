// Apply private AWS stages without selecting the blocked CloudFront distribution.
'use strict'
const {open,dir}=require('./prepare-aws.cjs')
const {spawnSync}=require('node:child_process')
const fs=require('node:fs')
const path=require('node:path')
const release=open()
const stage=process.argv[2]
const base=process.env.SHORTLY_APPLICATION_BASE_URL
if(!['kafka','tasks','services'].includes(stage))throw Error('Use kafka, tasks or services')
if(!base)throw Error('Set SHORTLY_APPLICATION_BASE_URL to the internal or approved public backend URL')
const tf=path.join(process.env.LOCALAPPDATA,'Microsoft/WinGet/Packages/Hashicorp.Terraform_Microsoft.Winget.Source_8wekyb3d8bbwe/terraform.exe')
const env={...process.env,AWS_PROFILE:'shortly',AWS_DEFAULT_REGION:'ap-south-1',TF_IN_AUTOMATION:'1',TF_VAR_activate_services:String(stage==='services'),TF_VAR_application_base_url:base}
for(const [key,value] of Object.entries(release.vars))env['TF_VAR_'+key]=value
env.TF_VAR_application_base_url=base
env.TF_VAR_activate_services=String(stage==='services')
if(stage==='kafka')env.TF_VAR_kafka_bundle_sha256=release.vars.kafka_bundle_sha256
const targets=stage==='kafka'?['aws_instance.kafka']:stage==='tasks'?['aws_ecs_task_definition.app']:['aws_ecs_task_definition.app','aws_ecs_service.app']
const plan=path.join(dir,stage+'.tfplan')
function run(args,stdio='pipe'){
  const x=spawnSync(tf,['-chdir=infrastructure/aws',...args],{env,encoding:'utf8',stdio,maxBuffer:64*1024*1024})
  if(x.status!==0){process.stderr.write(x.stderr||x.stdout||'');process.exit(x.status||1)}
  return x.stdout||''
}
run(['plan','-input=false','-no-color','-lock-timeout=2m','-out='+plan,...targets.map(t=>'-target='+t)])
const shown=spawnSync(tf,['-chdir=infrastructure/aws','show','-json',plan],{env,encoding:'utf8',maxBuffer:64*1024*1024})
if(shown.status!==0)throw Error(shown.stderr)
const data=JSON.parse(shown.stdout)
const bad=(data.resource_changes||[]).filter(r=>{
  const a=r.change?.actions||[]
  return a.includes('delete')||(a.includes('create')&&a.includes('delete'))
})
if(bad.length){for(const r of bad)console.error('Guard rejected',r.address,r.change.actions.join(','));process.exit(2)}
console.log((data.resource_changes||[]).length,'planned resources, no deletes or replacements')
run(['apply','-input=false',plan],'inherit')
