// Create and inspect a real plan before applying it. Deletes and replacements are rejected.
'use strict'
const {open,dir}=require('./prepare-aws.cjs')
const {spawnSync}=require('node:child_process')
const fs=require('node:fs')
const path=require('node:path')
const release=open()
const tf=path.join(process.env.LOCALAPPDATA,'Microsoft/WinGet/Packages/Hashicorp.Terraform_Microsoft.Winget.Source_8wekyb3d8bbwe/terraform.exe')
if(!fs.existsSync(tf))throw Error('Missing Terraform executable')
const plan=path.join(dir,'foundation.tfplan')
const env={...process.env,AWS_PROFILE:'shortly',AWS_DEFAULT_REGION:'ap-south-1',TF_IN_AUTOMATION:'1',TF_VAR_activate_services:'false'}
for(const key of Object.keys(env))if(/^TF_(VAR_|CLI_ARGS|LOG)/i.test(key))delete env[key]
env.TF_VAR_activate_services='false'
for(const [key,value] of Object.entries(release.vars))env['TF_VAR_'+key]=value
if(process.env.SHORTLY_APPLICATION_BASE_URL)env.TF_VAR_application_base_url=process.env.SHORTLY_APPLICATION_BASE_URL
delete env.TF_VAR_kafka_bundle_sha256
function run(args,stdio='pipe'){
  const result=spawnSync(tf,['-chdir=infrastructure/aws',...args],{env,encoding:'utf8',stdio,maxBuffer:64*1024*1024})
  if(result.status!==0){
    process.stderr.write(result.stderr||result.stdout||'')
    process.exit(result.status||1)
  }
  return result.stdout||''
}
run(['plan','-input=false','-no-color','-lock-timeout=2m','-out='+plan])
const jsonPath=path.join(dir,'foundation-plan.json')
run(['show','-json',plan], 'pipe')
const shown=spawnSync(tf,['-chdir=infrastructure/aws','show','-json',plan],{env,encoding:'utf8',maxBuffer:64*1024*1024})
if(shown.status!==0)throw Error(shown.stderr)
const parsed=JSON.parse(shown.stdout)
const bad=(parsed.resource_changes||[]).filter(r=>{
  const actions=r.change?.actions||[]
  const replacement=actions.includes('create')&&actions.includes('delete')
  const protectedResource=['aws_db_instance.db','aws_sns_topic.alerts'].includes(r.address)
  return actions.includes('delete') || replacement || (protectedResource && actions.some(a=>a==='create'||a==='delete'))
})
if(bad.length){
  console.error('Guard rejected plan changes:')
  for(const resource of bad)console.error(resource.address,resource.change.actions.join(','))
  process.exit(2)
}
fs.writeFileSync(jsonPath,shown.stdout,{flag:'w'})
console.log((parsed.resource_changes||[]).reduce((n,r)=>n+(r.change?.actions?.includes('create')?1:0),0),'creates, no deletes or replacements')
if(process.argv.includes('--plan-only'))process.exit(0)
run(['apply','-input=false',plan],'inherit')
