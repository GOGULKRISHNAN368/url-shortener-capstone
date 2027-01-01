// Owner-operated on the release workstation. Run from the repository root.
'use strict'
const child=require('node:child_process')
const assert=require('node:assert/strict')
const fs=require('node:fs')
const path=require('node:path')
const account='426527705034', region='ap-south-1', bucket='shortly-tfstate-'+account+'-'+region
const owner=process.env.SHORTLY_OWNER_PROFILE || (process.argv.includes('--owner-only') ? null : 'shortly-owner'), deploy='shortly', arn='arn:aws:iam::'+account
const input=name=>require('../infrastructure/aws/iam/'+name+'.json')
const access=arn+':policy/ShortlyReleaseAccess'
const env={...process.env,AWS_PAGER:''}
for(const key of Object.keys(env)) if(/^(AWS_(ACCESS_KEY_ID|SECRET_ACCESS_KEY|SESSION_TOKEN|ENDPOINT_URL.*|PROFILE|DEFAULT_PROFILE)|TF_(CLI_ARGS.*|VAR_.*|LOG.*|WORKSPACE|DATA_DIR))$/i.test(key)) delete env[key]
function aws(profile,args,missing){
  const profileArg=profile?[ '--profile',profile ]:[]
  const res=child.spawnSync('aws',[...args,...profileArg,'--region',region,'--output','json','--no-cli-pager'],{env,encoding:'utf8'})
  if(res.error) throw res.error
  if(res.status!==0){
    if(missing && missing.test(res.stderr)) return null
    throw Error(res.stderr)
  }
  return res.stdout.trim()?JSON.parse(res.stdout):{}
}
function s3(profile,op,args=[],missing){
  return aws(profile,['s3api',op,'--bucket',bucket,'--expected-bucket-owner',account,...args],missing)
}
function identity(profile){
  const id=aws(profile,['sts','get-caller-identity'])
  assert.equal(id.Account,account)
  if(profile===owner || profile===null) assert.notEqual(id.Arn,arn+':user/shortly-deployer')
  else assert.equal(id.Arn,arn+':user/shortly-deployer')
}
function check(){
  const ownerOnly=process.argv.includes('--owner-only') || !process.env.AWS_PROFILE
  if(!ownerOnly) identity(deploy)
  identity(owner)
  const version=aws(owner,['iam','get-policy','--policy-arn',access]).Policy.DefaultVersionId
  const live=aws(owner,['iam','get-policy-version','--policy-arn',access,'--version-id',version]).PolicyVersion.Document
  assert.deepEqual(live,input('release-access'),'Review the live ShortlyReleaseAccess document before continuing')
  console.log('Account, profiles and release policy verified:',version)
}
function verifyState(profile=deploy){
  assert.equal(s3(profile,'get-bucket-location').LocationConstraint,region)
  assert.equal(s3(profile,'get-bucket-versioning').Status,'Enabled')
  const pab=s3(profile,'get-public-access-block').PublicAccessBlockConfiguration
  for(const name of ['BlockPublicAcls','IgnorePublicAcls','BlockPublicPolicy','RestrictPublicBuckets']) assert.equal(pab[name],true)
  assert.equal(s3(profile,'get-bucket-encryption').ServerSideEncryptionConfiguration.Rules[0].ApplyServerSideEncryptionByDefault.SSEAlgorithm,'AES256')
  assert.deepEqual(JSON.parse(s3(profile,'get-bucket-policy').Policy),input('state-bucket'))
  console.log('State bucket controls verified in Mumbai')
}
function verifyRoles(){
  identity(deploy)
  const names=['shortly-link-execution','shortly-redirect-execution','shortly-analytics-execution','shortly-init-execution','shortly-kafka']
  const roles=aws(deploy,['iam','list-roles']).Roles.map(r=>r.RoleName)
  for(const name of names) assert(roles.includes(name),'Missing execution role: '+name)
  const profile=aws(deploy,['iam','get-instance-profile','--instance-profile-name','shortly-kafka'])
  assert(profile.InstanceProfile.Roles.some(r=>r.RoleName==='shortly-kafka'),'Kafka instance profile is not attached to shortly-kafka')
  console.log('Five execution roles and Kafka instance profile verified')
}
function setup(){
  check()
  const head=s3(owner,'head-bucket',[],/\(404\)/)
  if(head===null){
    aws(owner,['s3api','create-bucket','--bucket',bucket,'--create-bucket-configuration','LocationConstraint='+region])
  }else{
    assert.equal(s3(owner,'get-bucket-location').LocationConstraint,region)
    const existing=s3(owner,'get-bucket-policy',[],/NoSuchBucketPolicy/)
    if(existing) assert.deepEqual(JSON.parse(existing.Policy),input('state-bucket'),'Refusing to replace a different bucket policy')
    else assert.equal(s3(owner,'list-objects-v2',['--max-keys','1','--no-paginate']).KeyCount,0,'Refusing to change a populated bucket')
  }
  s3(owner,'put-public-access-block',['--public-access-block-configuration','BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true'])
  s3(owner,'put-bucket-encryption',['--server-side-encryption-configuration','Rules=[{ApplyServerSideEncryptionByDefault={SSEAlgorithm=AES256}}]'])
  if(s3(owner,'get-bucket-versioning').Status!=='Enabled'){
    s3(owner,'put-bucket-versioning',['--versioning-configuration','Status=Enabled'])
    console.log('Allow 15 minutes for initial versioning propagation before the roles command.')
  }
  s3(owner,'put-bucket-policy',['--policy','file://infrastructure/aws/iam/state-bucket.json'])
  verifyState(owner)
  const paths=aws(owner,['iam','list-roles']).Roles.map(r=>r.Path)
  const linked=input('owner').Statement.find(s=>s.Action?.includes('iam:CreateServiceLinkedRole'))
  for(const service of linked.Condition.StringEquals['iam:AWSServiceName']){
    if(!paths.includes('/aws-service-role/'+service+'/')){
      aws(owner,['iam','create-service-linked-role','--aws-service-name',service])
      console.log('Created service-linked role for',service)
    }
  }
}
function roles(){
  check()
  verifyState(owner)
  assert(process.stdin.isTTY,'Run interactively to review both Terraform plans')
  for(const name of ['infrastructure/aws/terraform.tfstate',path.join(process.env.LOCALAPPDATA,'ShortlyRelease','terraform.tfstate')])
    assert(!fs.existsSync(name),'Review existing local state first')
  const {vars}=require('./prepare-aws.cjs').open()
  assert.equal(vars.account_id,account)
  assert.match(vars.image_sha,/^[a-f0-9]{64}$/)
  assert(vars.owner_email)
  function tf(args){
    const res=child.spawnSync('terraform',['-chdir=infrastructure/aws',...args],{env,stdio:'inherit'})
    if(res.status!==0) throw Error('Terraform stopped. Review state before retrying.')
  }
  tf(['init','-backend=false','-input=false','-lockfile=readonly'])
  for(const [key,value] of Object.entries(vars)) if(key!=='kafka_bundle_sha256') env['TF_VAR_'+key]=value
  env.TF_VAR_activate_services='false'
  tf(['apply','-lock-timeout=2m','-target=aws_budgets_budget.demo'])
  delete env.TF_VAR_role_profile
  tf(['apply','-lock-timeout=2m','-target=aws_iam_role_policy.execution','-target=aws_iam_role_policy.bootstrap','-target=aws_iam_role_policy.broker'])
  const state=path.join('infrastructure','aws','terraform.tfstate')
  assert(fs.existsSync(state),'Owner role stage did not produce Terraform state')
  aws(owner,['s3api','put-object','--bucket',bucket,'--key','demo/terraform.tfstate','--body',state,'--server-side-encryption','AES256'])
  console.log('Owner state uploaded to the protected S3 backend. The deployer can now initialize and continue.')
  console.log('Owner stages completed. End the temporary owner session.')
}
if(require.main===module){
  const command=new Map([['check',check],['bootstrap',setup],['roles',roles],['verify-roles',verifyRoles],['verify-state',()=>{
    if(process.argv.includes('--owner-only')) { identity(owner); verifyState(owner) }
    else { identity(deploy); verifyState() }
  }]]).get(process.argv[2])
  if(!command) throw Error('Use check, bootstrap, roles or verify-state')
  command()
}
module.exports={setup,verifyState,check}
