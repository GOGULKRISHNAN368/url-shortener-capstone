// Publish the encrypted local release to existing AWS resources without printing secret values.
'use strict'
const {open}=require('./prepare-aws.cjs')
const {spawnSync}=require('node:child_process')
const fs=require('node:fs')
const path=require('node:path')
const crypto=require('node:crypto')
const release=open()
const region='ap-south-1', account='426527705034'
const dir=path.join(process.env.LOCALAPPDATA,'ShortlyRelease')
const env={...process.env,AWS_PROFILE:'shortly',AWS_DEFAULT_REGION:region,AWS_PAGER:''}
function run(command,args,options={}){
  const result=spawnSync(command,args,{env,encoding:'buffer',windowsHide:true,...options})
  if(result.status!==0)throw Error(command+' failed: '+(result.stderr||Buffer.alloc(0)).toString().slice(-1200))
  return result.stdout||Buffer.alloc(0)
}
function bucket(){
  return run('terraform',['-chdir=infrastructure/aws','output','-raw','broker_bucket']).toString().trim()
}
function publish(){
  const password=run('aws',['ecr','get-login-password','--region',region])
  const login=spawnSync('docker',['login','--username','AWS','--password-stdin',account+'.dkr.ecr.'+region+'.amazonaws.com'],{input:password,encoding:'buffer',windowsHide:true})
  if(login.status!==0)throw Error('Docker ECR login failed')
  for(const service of ['link','redirect','analytics']){
    const local='shortly-'+service+':'+release.vars.image_sha
    const remote=account+'.dkr.ecr.'+region+'.amazonaws.com/shortly/'+service+'-service:'+release.vars.image_sha
    run('docker',['tag',local,remote])
    run('docker',['push',remote],{stdio:'inherit'})
    console.log('Published',service)
  }
}
function putSecret(name,value){
  const file=path.join(dir,'secret-input-'+crypto.randomBytes(12).toString('hex')+'.json')
  try{
    fs.writeFileSync(file,JSON.stringify({SecretId:'shortly/demo/'+name,SecretString:value}),{flag:'wx'})
    run('aws',['secretsmanager','put-secret-value','--cli-input-json','file://'+file])
  }finally{try{fs.rmSync(file,{force:true})}catch{}}
}
function secrets(){
  for(const [name,value] of Object.entries(release.secrets))putSecret(name,value)
  console.log('Delivered',Object.keys(release.secrets).length,'application secrets')
}
function broker(){
  const file=path.join(dir,'broker-upload-'+crypto.randomBytes(12).toString('hex')+'.tgz')
  try{
    fs.writeFileSync(file,release.broker,{flag:'wx'})
    run('aws',['s3api','put-object','--bucket',bucket(),'--key','broker.tgz','--body',file,'--server-side-encryption','AES256'])
  }finally{try{fs.rmSync(file,{force:true})}catch{}}
  console.log('Uploaded broker bundle with SHA256',release.vars.kafka_bundle_sha256)
}
const command=process.argv[2]
if(!['publish','secrets','broker'].includes(command))throw Error('Use publish, secrets or broker')
if(command==='publish')publish()
if(command==='secrets')secrets()
if(command==='broker')broker()
