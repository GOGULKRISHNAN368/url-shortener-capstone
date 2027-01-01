// Read-only: never persist a plaintext plan in the synchronised workspace.
const {open}=require('./prepare-aws.cjs')
const {spawnSync}=require('node:child_process')
const path=require('node:path')
const fs=require('node:fs')
const release=open()
const env={...process.env,AWS_PROFILE:'shortly',AWS_DEFAULT_REGION:'ap-south-1',TF_IN_AUTOMATION:'1'}
for(const name of Object.keys(env)) if(/^(TF_(VAR_|CLI_ARGS|LOG|WORKSPACE|DATA_DIR)|AWS_(ACCESS_KEY_ID|SECRET_ACCESS_KEY|SESSION_TOKEN|ENDPOINT_URL))/i.test(name)) delete env[name]
for(const [key,value] of Object.entries(release.vars)) env['TF_VAR_'+key]=value
if(process.env.SHORTLY_APPLICATION_BASE_URL) env.TF_VAR_application_base_url=process.env.SHORTLY_APPLICATION_BASE_URL
const stage=process.argv[2] || '--foundation'
if(process.argv.length>3 || !['--foundation','--broker','--active','--roles','--budget'].includes(stage)) throw Error('Unknown stage')
env.TF_VAR_activate_services=String(stage==='--active')
const broker=['--active','--broker'].includes(stage)
if(!broker) delete env.TF_VAR_kafka_bundle_sha256
const targets=stage==='--budget'?['aws_budgets_budget.demo']:stage==='--roles'?
  ['aws_iam_role_policy.execution','aws_iam_role_policy.bootstrap','aws_iam_role_policy.broker']:[]
const tf=path.join(process.env.LOCALAPPDATA,'Microsoft/WinGet/Packages/Hashicorp.Terraform_Microsoft.Winget.Source_8wekyb3d8bbwe/terraform.exe')
if(!fs.existsSync(tf))throw Error('Missing Terraform executable')
const result=spawnSync(tf,['-chdir=infrastructure/aws','plan','-input=false','-no-color','-lock-timeout=2m',...targets.map(t=>'-target='+t)],{env,encoding:'utf8',maxBuffer:32*1024*1024})
if(result.status!==0){
  console.error((result.stderr||'').split('\n').filter(s=>s.startsWith('Error:')||s.includes('not authorized to perform:')).join('\n').slice(0,800))
  process.exit(1)
}
const addresses=Array.from(result.stdout.matchAll(/# (aws_\S+) will be created/g),m=>m[1])
const summary=result.stdout.match(/Plan: [^\n]+/)?.[0]
if(!summary && result.stdout.includes('No changes.')) {
  console.log('No changes for',stage)
  process.exit(0)
}
if(!summary?.includes('0 to destroy') || (!broker && addresses.includes('aws_instance.kafka[0]')) ||
   (stage==='--budget' && addresses.some(a=>a!=='aws_budgets_budget.demo[0]'))) {
  console.error(summary || 'No plan summary')
  console.error(addresses.join('\n'))
  console.error(result.stdout.split('\n').filter(line=>line.includes('will be destroyed') || line.includes('must be replaced')).join('\n'))
  throw Error('Unexpected deployment plan')
}
console.log(summary,addresses.length,'addresses, activation:',env.TF_VAR_activate_services)
console.log('Secret metadata:',addresses.filter(a=>a.startsWith('aws_secretsmanager_secret.')).length)
